package net.thunderbird.library.outlook.pst.internal.writer

private const val NODE_ID_MESSAGE_STORE = 0x21
private const val NODE_ID_NAME_MAP = 0x61
private const val NODE_ID_ROOT_FOLDER = 0x122
private const val NODE_ID_SEARCH_MANAGEMENT_QUEUE = 0x1E1
private const val NODE_ID_SEARCH_ACTIVITY_LIST = 0x201
private const val NODE_ID_HIERARCHY_TEMPLATE = 0x60D
private const val NODE_ID_CONTENTS_TEMPLATE = 0x60E
private const val NODE_ID_ASSOCIATED_CONTENTS_TEMPLATE = 0x60F
private const val NODE_ID_SEARCH_CONTENTS_TEMPLATE = 0x610
private const val NODE_ID_ATTACHMENT_TEMPLATE = 0x671
private const val NODE_ID_RECIPIENT_TEMPLATE = 0x692
private const val NODE_ID_SPAM_SEARCH_FOLDER = 0x2223

private const val NODE_TYPE_COUNT = 32
private const val NODE_TYPE_MASK = 0x1F
private const val NODE_TYPE_FOLDER = 0x02
private const val NODE_TYPE_SEARCH_FOLDER = 0x03
private const val NODE_TYPE_MESSAGE = 0x04
private const val NODE_TYPE_ASSOCIATED_MESSAGE = 0x08
private const val NODE_TYPE_HIERARCHY_TABLE = 0x0D
private const val NODE_TYPE_CONTENTS_TABLE = 0x0E
private const val NODE_TYPE_ASSOCIATED_CONTENTS_TABLE = 0x0F

private const val FIRST_INDEX = 0x400
private const val FIRST_SEARCH_FOLDER_INDEX = 0x4000
private const val FIRST_ASSOCIATED_MESSAGE_INDEX = 0x8000
private const val FIRST_MESSAGE_INDEX = 0x10000

/** The visible root folder, the deleted items and the search root exist. */
private const val VALID_FOLDER_MASK = 0x89
private const val NAME_BUCKET_COUNT = 251

/** "PidLidSideEffects", which belongs to the first set in the list. */
private const val NAMED_PROPERTY = 0x8510
private const val NAMED_PROPERTY_SET = 3 shl 1

/** {00062008-0000-0000-C000-000000000046} */
@Suppress("MagicNumber")
private val COMMON_PROPERTY_SET = intArrayOf(
    0x08, 0x20, 0x06, 0x00, 0x00, 0x00, 0x00, 0x00, 0xC0, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x46,
)

private const val ID_SIZE = 16
private const val CONTAINER_CLASS_MAIL = "IPF.Note"

/**
 * Writes the folders and lists of messages. Also adds everything else that must exist in a file. See [MS-PST] sections
 * 2.4 and 2.7.
 */
internal class MessagingWriter(
    private val database: NodeDatabaseWriter,
    private val name: String,
    private val fileId: ByteArray,
) {
    private var lastFolderIndex = FIRST_INDEX
    private var lastMessageIndex = FIRST_MESSAGE_INDEX
    private val rootFolder = Folder(NODE_ID_ROOT_FOLDER, NODE_ID_ROOT_FOLDER, name = "", containerClass = null)
    private val visibleRootFolder = addFolder("Top of Personal Folders", rootFolder, containerClass = null)
    private val searchRootFolder = addFolder("Search Root", rootFolder, containerClass = null)
    private val deletedItemsFolder = addFolder("Deleted Items", visibleRootFolder)
    private val folders = mutableMapOf<Int, Folder>()

    init {
        require(fileId.size == ID_SIZE)
    }

    fun addFolder(name: String, parentId: Int?): Int {
        val parent = if (parentId == null) visibleRootFolder else folders.getValue(parentId)
        return addFolder(name, parent).also { folders[it.id] = it }.id
    }

    fun addMessage(folderId: Int, message: WrittenMessage, isRead: Boolean) {
        val folder = folders.getValue(folderId)
        lastMessageIndex++
        val id = (lastMessageIndex shl NODE_TYPE_BITS) or NODE_TYPE_MESSAGE
        database.addMessageNode(id, message.content, folderId)
        folder.contents.addRow(id, message.columnValues)
        folder.messageCount++
        if (!isRead) folder.unreadCount++
    }

    fun finish() {
        writeMessageStore()
        writeNameMap()
        database.addNode(NODE_ID_SEARCH_MANAGEMENT_QUEUE, NodeContent(dataId = 0))
        database.addNode(NODE_ID_SEARCH_ACTIVITY_LIST, NodeContent(dataId = 0))
        writeTemplates()

        val spamSearchFolder =
            Folder(
                NODE_ID_SPAM_SEARCH_FOLDER,
                NODE_ID_ROOT_FOLDER,
                name = "SPAM Search Folder 2",
                containerClass = null,
            )
        rootFolder.subfolders += spamSearchFolder
        database.addNode(
            spamSearchFolder.id,
            database.writeProperties(spamSearchFolder.properties),
            spamSearchFolder.parentId,
        )
        listOf(rootFolder, visibleRootFolder, searchRootFolder, deletedItemsFolder).forEach(::writeFolder)
        folders.values.forEach(::writeFolder)
        database.finish(createLastIndexes())
    }

    private fun addFolder(name: String, parent: Folder, containerClass: String? = CONTAINER_CLASS_MAIL): Folder {
        lastFolderIndex++
        require(lastFolderIndex < FIRST_MESSAGE_INDEX) { "Too many folders" }
        val id = (lastFolderIndex shl NODE_TYPE_BITS) or NODE_TYPE_FOLDER
        return Folder(id, parent.id, name, containerClass).also { parent.subfolders += it }
    }

    private fun writeMessageStore() {
        val properties = mapOf(
            PropertyIds.RECORD_KEY to binaryValue(fileId),
            PropertyIds.DISPLAY_NAME to stringValue(name),
            PropertyIds.REPL_FLAGS to intValue(0),
            PropertyIds.VALID_FOLDER_MASK to intValue(VALID_FOLDER_MASK),
            PropertyIds.VISIBLE_ROOT_ENTRY_ID to createEntryId(visibleRootFolder),
            PropertyIds.DELETED_ITEMS_ENTRY_ID to createEntryId(deletedItemsFolder),
            PropertyIds.SEARCH_ROOT_ENTRY_ID to createEntryId(searchRootFolder),
            PropertyIds.PASSWORD to intValue(0),
        )
        database.addNode(NODE_ID_MESSAGE_STORE, database.writeProperties(properties))
    }

    /**
     * Contains the names of additional properties. Not all programs can open files without any of them, so this adds
     * one that is known to Outlook, but not used by the messages. See [MS-PST] section 2.4.7.
     */
    private fun writeNameMap() {
        val entry = buildBytes { int(NAMED_PROPERTY).short(NAMED_PROPERTY_SET).short(0) }
        val bucket = (NAMED_PROPERTY xor NAMED_PROPERTY_SET) % NAME_BUCKET_COUNT
        val properties = mapOf(
            PropertyIds.NAME_ID_BUCKET_COUNT to intValue(NAME_BUCKET_COUNT),
            PropertyIds.NAME_ID_GUIDS to binaryValue(buildBytes { COMMON_PROPERTY_SET.forEach(::byte) }),
            PropertyIds.NAME_ID_ENTRIES to binaryValue(entry),
            PropertyIds.NAME_ID_STRINGS to binaryValue(ByteArray(0)),
            PropertyIds.NAME_ID_FIRST_BUCKET + bucket to binaryValue(entry),
        )
        database.addNode(NODE_ID_NAME_MAP, database.writeProperties(properties))
    }

    private fun writeTemplates() {
        val templates = mapOf(
            NODE_ID_HIERARCHY_TEMPLATE to TableLayouts.HIERARCHY,
            NODE_ID_CONTENTS_TEMPLATE to TableLayouts.CONTENTS,
            NODE_ID_ASSOCIATED_CONTENTS_TEMPLATE to TableLayouts.ASSOCIATED_CONTENTS,
            NODE_ID_SEARCH_CONTENTS_TEMPLATE to TableLayouts.SEARCH_CONTENTS,
            NODE_ID_ATTACHMENT_TEMPLATE to TableLayouts.ATTACHMENTS,
            NODE_ID_RECIPIENT_TEMPLATE to TableLayouts.RECIPIENTS_TEMPLATE,
        )
        templates.forEach { (id, layout) -> database.addNode(id, TableWriter(database, layout).finish()) }
    }

    private fun writeFolder(folder: Folder) {
        val hierarchy = TableWriter(database, TableLayouts.HIERARCHY)
        folder.subfolders.sortedBy { it.id }.forEach { hierarchy.addRow(it.id, it.properties) }
        val associatedContents = TableWriter(database, TableLayouts.ASSOCIATED_CONTENTS)

        database.addNode(folder.id, database.writeProperties(folder.properties), folder.parentId)
        database.addNode(folder.getTableId(NODE_TYPE_HIERARCHY_TABLE), hierarchy.finish())
        database.addNode(folder.getTableId(NODE_TYPE_CONTENTS_TABLE), folder.contents.finish())
        database.addNode(folder.getTableId(NODE_TYPE_ASSOCIATED_CONTENTS_TABLE), associatedContents.finish())
    }

    private fun createEntryId(folder: Folder) = binaryValue(buildBytes { int(0).bytes(fileId).int(folder.id) })

    private fun createLastIndexes() = IntArray(NODE_TYPE_COUNT) { type ->
        when (type) {
            NODE_TYPE_FOLDER,
            NODE_TYPE_HIERARCHY_TABLE,
            NODE_TYPE_CONTENTS_TABLE,
            NODE_TYPE_ASSOCIATED_CONTENTS_TABLE,
            -> lastFolderIndex

            NODE_TYPE_MESSAGE -> lastMessageIndex

            NODE_TYPE_SEARCH_FOLDER -> FIRST_SEARCH_FOLDER_INDEX

            NODE_TYPE_ASSOCIATED_MESSAGE -> FIRST_ASSOCIATED_MESSAGE_INDEX

            else -> FIRST_INDEX
        }
    }

    private inner class Folder(
        val id: Int,
        val parentId: Int,
        private val name: String,
        private val containerClass: String?,
    ) {
        val subfolders = mutableListOf<Folder>()
        val contents by lazy { TableWriter(database, TableLayouts.CONTENTS) }
        var messageCount = 0
        var unreadCount = 0

        val properties: Map<Int, PropertyValue>
            get() = buildMap {
                put(PropertyIds.DISPLAY_NAME, stringValue(name))
                put(PropertyIds.CONTENT_COUNT, intValue(messageCount))
                put(PropertyIds.UNREAD_COUNT, intValue(unreadCount))
                put(PropertyIds.HAS_SUBFOLDERS, booleanValue(subfolders.isNotEmpty()))
                containerClass?.let { put(PropertyIds.CONTAINER_CLASS, stringValue(it)) }
            }

        fun getTableId(type: Int): Int = id and NODE_TYPE_MASK.inv() or type
    }
}
