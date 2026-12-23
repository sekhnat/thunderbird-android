package net.thunderbird.library.outlook.pst

private const val ROOT_ID = 0x122

internal class TestFolder(
    val name: String,
    val messages: List<TestMessage> = emptyList(),
    val folders: List<TestFolder> = emptyList(),
    val containerClass: String? = "IPF.Note",
    val type: PstFolder.Type = PstFolder.Type.REGULAR,
    val hasContentsTable: Boolean = true,
)

internal class TestMessage(
    val properties: Map<Int, TestValue> = emptyMap(),
    val recipients: List<Map<Int, TestValue>> = emptyList(),
    val attachments: List<TestAttachment> = emptyList(),
)

internal class TestAttachment(val properties: Map<Int, TestValue>, val message: TestMessage? = null)

internal fun message(subject: String, vararg properties: Pair<Int, TestValue>) = TestMessage(
    mapOf(0x001A to string("IPM.Note"), 0x0037 to string(subject), 0x0E08 to int(1000)) + properties,
)

/**
 * Creates the structures of the messaging layer. See [MS-PST] section 2.4.
 */
internal class TestPst(private val writer: PstWriter = PstWriter()) {
    private val propertyWriter = PropertyWriter(writer)
    private var nextIndex = 0x400
    private val specialFolderIds = mutableMapOf<PstFolder.Type, Int>()

    fun build(folders: List<TestFolder>): TestSource {
        val visibleRootId = nextId(type = 2)
        val visibleRoot = TestFolder("Top of Personal Folders", folders = folders)
        addFolder(visibleRootId, visibleRoot, parentId = ROOT_ID)
        addNode(
            ROOT_ID,
            propertyWriter.addProperties(
                mapOf(
                    0x3001 to string(""),
                    0x36D8 to binaryList(
                        List(4) {
                            ByteArray(0)
                        } + entryId(specialFolderIds[PstFolder.Type.JUNK] ?: 0),
                    ),
                ),
            ),
            parentId = ROOT_ID,
        )
        addNode(
            0x21,
            propertyWriter.addProperties(
                mapOf(
                    0x0FF9 to binary(ByteArray(16) { it.toByte() }),
                    0x35E0 to binary(entryId(visibleRootId)),
                    0x35E3 to binary(entryId(specialFolderIds[PstFolder.Type.DELETED_ITEMS] ?: 0)),
                ),
            ),
        )
        return writer.build()
    }

    private fun addFolder(id: Int, folder: TestFolder, parentId: Int) {
        specialFolderIds[folder.type] = id
        val childIds = folder.folders.map { child -> nextId(type = 2).also { addFolder(it, child, parentId = id) } }
        val messages = folder.messages.associateBy { nextId(type = 4) }
        messages.forEach { (messageId, message) -> addNode(messageId, addMessage(message), parentId = id) }

        val properties = mapOf(0x3001 to string(folder.name)) +
            listOfNotNull(folder.containerClass?.let { 0x3613 to string(it) })
        addNode(id, propertyWriter.addProperties(properties), parentId)
        addNode(getTableId(id, type = 0x0D), propertyWriter.addTable(childIds.associateWith { emptyMap() }))
        if (folder.hasContentsTable) {
            val rows = messages.mapValues { (_, message) ->
                message.properties.filterKeys { it == 0x0037 || it == 0x0E08 }
            }
            addNode(getTableId(id, type = 0x0E), propertyWriter.addTable(rows, staleRows = 1))
        }
    }

    private fun addMessage(message: TestMessage): Pair<Long, Long> {
        val subnodes = mutableMapOf<Int, Pair<Long, Long>>()
        if (message.recipients.isNotEmpty()) {
            subnodes[0x692] = propertyWriter.addTable(message.recipients.withIndex().associate { it.index to it.value })
        }
        if (message.attachments.isNotEmpty()) {
            val attachments = message.attachments.withIndex().associate { ((it.index + 0x401) shl 5 or 5) to it.value }
            subnodes[0x671] = propertyWriter.addTable(attachments.mapValues { emptyMap() })
            attachments.forEach { (id, attachment) -> subnodes[id] = addAttachment(attachment) }
        }
        return propertyWriter.addProperties(message.properties, subnodes)
    }

    private fun addAttachment(attachment: TestAttachment): Pair<Long, Long> {
        val objects = attachment.message?.let {
            val (dataId, subnodesId) = addMessage(it)
            mapOf(0x3701 to TestObject(dataId, subnodesId))
        }
        return propertyWriter.addProperties(attachment.properties, objects = objects.orEmpty())
    }

    private fun addNode(id: Int, blockIds: Pair<Long, Long>, parentId: Int = 0) {
        writer.addNode(id, blockIds.first, blockIds.second, parentId)
    }

    private fun nextId(type: Int): Int = (nextIndex++ shl 5) or type

    private fun getTableId(folderId: Int, type: Int): Int = folderId and 0x1F.inv() or type

    private fun entryId(nodeId: Int) = ByteArray(20) + bytes { int(nodeId) }
}

internal fun TestSource.open(): PstFile = PstFile.open(this)
