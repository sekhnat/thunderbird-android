package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream

private const val RECIPIENT_TABLE_NODE_ID = 0x692
private const val ATTACHMENT_TABLE_NODE_ID = 0x671

/**
 * See [MS-PST] section 2.4.5.
 */
internal class PstMessageStorage(private val database: NodeDatabase, node: Node) : MessageStorage {
    override val properties = PropertyList(database, node)

    override fun forEachRecipient(action: (PropertyRow) -> Unit) {
        properties.subnodes[RECIPIENT_TABLE_NODE_ID]?.let { Table(database, it).forEachRow(action) }
    }

    override fun readAttachments(): List<AttachmentStorage> {
        val tableNode = properties.subnodes[ATTACHMENT_TABLE_NODE_ID] ?: return emptyList()
        return Table(database, tableNode).rowIds.map { id ->
            PstAttachmentStorage(database, properties.subnodes[id] ?: damaged("Attachment doesn't exist"))
        }
    }
}

private class PstAttachmentStorage(private val database: NodeDatabase, node: Node) : AttachmentStorage {
    override val properties = PropertyList(database, node)

    override fun openObject(): InputStream? {
        return properties.getObject(PROPERTY_ATTACHMENT_DATA)?.let { database.openData(it).openStream() }
    }

    override fun readMessage(): MessageStorage? {
        return properties.getObject(PROPERTY_ATTACHMENT_DATA)?.let { PstMessageStorage(database, it) }
    }
}
