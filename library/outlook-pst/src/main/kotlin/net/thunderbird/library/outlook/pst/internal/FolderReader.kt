package net.thunderbird.library.outlook.pst.internal

import java.nio.charset.Charset
import net.thunderbird.library.outlook.pst.PstException
import net.thunderbird.library.outlook.pst.PstFolder

private const val ROOT_FOLDER_ID = 0x122
private const val NODE_TYPE_MASK = 0x1F
private const val NODE_TYPE_FOLDER = 0x02
private const val NODE_TYPE_MESSAGE = 0x04
private const val NODE_TYPE_HIERARCHY_TABLE = 0x0D
private const val NODE_TYPE_CONTENTS_TABLE = 0x0E
private const val MAX_DEPTH = 64

private const val PROPERTY_DISPLAY_NAME = 0x3001
private const val PROPERTY_CONTAINER_CLASS = 0x3613
private const val PROPERTY_VISIBLE_ROOT_ENTRY_ID = 0x35E0
private const val PROPERTY_DELETED_ITEMS_ENTRY_ID = 0x35E3
private const val PROPERTY_SPECIAL_FOLDER_ENTRY_IDS = 0x36D8
private const val COLUMN_MESSAGE_SIZE = 0x0E08

/** The position of the junk folder in the list of special folders. */
private const val JUNK_INDEX = 4
private const val JUNK_NAME = "Junk E-mail"

private const val ENTRY_ID_SIZE = 24
private const val ENTRY_ID_NODE_OFFSET = 20

private const val MAIL_CONTAINER_CLASS = "IPF.Note"

/**
 * Reads the folder tree. See [MS-PST] section 2.4.4.
 */
@Suppress("TooManyFunctions")
internal class FolderReader(
    private val database: NodeDatabase,
    private val store: PropertyList,
    private val charset: Charset,
    private val onDamagedFolder: (PstException) -> Unit,
) {
    private val childFolders = mutableMapOf<Int, MutableList<Int>>()
    private val messages = mutableMapOf<Int, MutableList<Int>>()
    private val visitedIds = mutableSetOf<Int>()
    private val folders = mutableListOf<PstFolder>()
    private val deletedItemsId = store.getBinary(PROPERTY_DELETED_ITEMS_ENTRY_ID)?.let { getNodeId(Bytes(it)) }
    private var junkId: Int? = null

    fun readFolders(): List<PstFolder> {
        readParents()
        // Folders outside of this one are only used internally.
        val rootId = store.getBinary(PROPERTY_VISIBLE_ROOT_ENTRY_ID)?.let { getNodeId(Bytes(it)) }
            ?.takeIf { database.findNode(it) != null }
            ?: ROOT_FOLDER_ID
        tryOrReport { junkId = readJunkId(ROOT_FOLDER_ID) }
        visitedIds += rootId
        // Usually empty, but some programs store messages here.
        tryOrReport { readRootMessages(rootId) }
        readChildFolders(rootId, parentPath = emptyList())
        return folders
    }

    /**
     * Every folder and message knows the folder it belongs to. This finds items missing in the tables of the folders.
     */
    private fun readParents() = tryOrReport {
        database.forEachNode { id, parentId ->
            if (id == parentId) return@forEachNode
            when (id and NODE_TYPE_MASK) {
                NODE_TYPE_FOLDER -> childFolders.getOrPut(parentId) { mutableListOf() } += id
                NODE_TYPE_MESSAGE -> messages.getOrPut(parentId) { mutableListOf() } += id
            }
        }
    }

    private fun readRootMessages(rootId: Int) {
        if (messages[rootId].isNullOrEmpty()) return
        val properties = PropertyList(database, database.getNode(rootId))
        folders += createFolder(rootId, properties, path = listOf(readName(properties)))
    }

    private fun readChildFolders(parentId: Int, parentPath: List<String>) {
        if (parentPath.size >= MAX_DEPTH) return
        val ids = readTableIds(parentId, NODE_TYPE_HIERARCHY_TABLE).filter { it and NODE_TYPE_MASK == NODE_TYPE_FOLDER }
        (ids + childFolders[parentId].orEmpty()).distinct().forEach { id ->
            if (visitedIds.add(id)) {
                val path = parentPath + (tryOrReport { readFolder(id, parentPath) } ?: "?")
                readChildFolders(id, path)
            }
        }
    }

    /** Returns the name of the folder. */
    private fun readFolder(id: Int, parentPath: List<String>): String {
        val properties = PropertyList(database, database.getNode(id))
        val name = readName(properties)
        if (junkId == null) junkId = readJunkId(properties)
        folders += createFolder(id, properties, parentPath + name)
        return name
    }

    private fun createFolder(id: Int, properties: PropertyList, path: List<String>): PstFolder {
        val containerClass = properties.getString(PROPERTY_CONTAINER_CLASS, charset)?.ifEmpty { null }
        return PstFolder(
            id = id,
            path = path,
            type = when {
                id == deletedItemsId -> PstFolder.Type.DELETED_ITEMS
                id == junkId || path.last().equals(JUNK_NAME, ignoreCase = true) -> PstFolder.Type.JUNK
                else -> PstFolder.Type.REGULAR
            },
            containsMail = containerClass?.startsWith(MAIL_CONTAINER_CLASS, ignoreCase = true) ?: true,
            messageIds = (readTableIds(id, NODE_TYPE_CONTENTS_TABLE) + messages[id].orEmpty())
                .filter { it and NODE_TYPE_MASK == NODE_TYPE_MESSAGE }
                .distinct(),
            totalSize = readTotalSize(id),
        )
    }

    private fun readName(properties: PropertyList): String {
        return properties.getString(PROPERTY_DISPLAY_NAME, charset)?.trim()?.ifEmpty { null } ?: "?"
    }

    private fun readTableIds(folderId: Int, type: Int): Collection<Int> {
        return tryOrNull { findTable(folderId, type)?.rowIds }.orEmpty()
    }

    private fun readTotalSize(folderId: Int): Long {
        var size = 0L
        tryOrNull {
            findTable(folderId, NODE_TYPE_CONTENTS_TABLE)?.forEachRow { row ->
                size += row.getInt(COLUMN_MESSAGE_SIZE)?.coerceAtLeast(0) ?: 0
            }
        }
        return size
    }

    private fun findTable(folderId: Int, type: Int): Table? {
        return database.findNode(folderId and NODE_TYPE_MASK.inv() or type)?.let { Table(database, it) }
    }

    private fun readJunkId(folderId: Int): Int? {
        return database.findNode(folderId)?.let { readJunkId(PropertyList(database, it)) }
    }

    private fun readJunkId(properties: PropertyList): Int? {
        return properties.getBinaryList(PROPERTY_SPECIAL_FOLDER_ENTRY_IDS).getOrNull(JUNK_INDEX)?.let(::getNodeId)
    }

    private fun getNodeId(entryId: Bytes): Int? {
        return if (entryId.size == ENTRY_ID_SIZE) entryId.int(ENTRY_ID_NODE_OFFSET) else null
    }

    private fun <T> tryOrReport(block: () -> T): T? = try {
        block()
    } catch (e: PstException) {
        onDamagedFolder(e)
        null
    }

    /** Used for tables. Their contents can also be determined in another way. */
    private fun <T> tryOrNull(block: () -> T): T? = try {
        block()
    } catch (_: PstException) {
        null
    }
}
