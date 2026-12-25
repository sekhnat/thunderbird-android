package net.thunderbird.library.outlook.pst.internal.writer

import java.io.IOException
import java.io.InputStream
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstMessage
import net.thunderbird.library.outlook.pst.internal.TYPE_BINARY

private const val NODE_ID_RECIPIENT_TABLE = 0x692
private const val NODE_ID_ATTACHMENT_TABLE = 0x671
private const val NODE_TYPE_MESSAGE = 0x04
private const val NODE_TYPE_ATTACHMENT = 0x05
private const val FIRST_ATTACHMENT_INDEX = 0x401

private const val METHOD_FILE = 1
private const val METHOD_MESSAGE = 5
private const val FLAG_REFERENCED_BY_HTML = 4
private const val DEFAULT_MESSAGE_NAME = "Message"

/**
 * @property columnValues The properties for the list of messages in a folder.
 * @property isComplete Whether the contents of all attachments could be read.
 */
internal class WrittenMessage(
    val content: NodeContent,
    val columnValues: Map<Int, PropertyValue>,
    val size: Int,
    val isComplete: Boolean,
)

/**
 * Writes messages with their recipients and attachments. See [MS-PST] section 2.4.5.
 */
internal class MessageWriter(private val database: NodeDatabaseWriter) {
    private val buffer = ByteArray(MAX_BLOCK_DATA_SIZE)

    /**
     * Everything except for the contents of attached files is read before anything is written. If that fails, the file
     * is not changed.
     */
    fun write(message: PstMessage): WrittenMessage = write(PreparedMessage(message))

    private fun write(message: PreparedMessage): WrittenMessage {
        val subnodes = Subnodes(database)
        subnodes.add(NODE_ID_RECIPIENT_TABLE, writeRecipients(message))
        val attachments = message.attachments.map { writeAttachment(it) }
        if (attachments.isNotEmpty()) writeAttachmentTable(subnodes, attachments)

        val textSize = message.properties.values.sumOf {
            if (it is PropertyValue.Data) it.value.size else Long.SIZE_BYTES
        }
        val size = attachments.fold(textSize) { size, attachment -> addSizes(size, attachment.size) }
        val properties = message.properties + mapOf(
            PropertyIds.MESSAGE_FLAGS to intValue(message.message.getFlags(attachments.isNotEmpty())),
            PropertyIds.MESSAGE_SIZE to intValue(size),
        )
        return WrittenMessage(
            content = database.writeProperties(properties, subnodes),
            columnValues = properties.toColumnValues(),
            size = size,
            isComplete = attachments.all { it.isComplete },
        )
    }

    private fun writeRecipients(message: PreparedMessage): NodeContent {
        val table = TableWriter(database, TableLayouts.RECIPIENTS)
        message.recipients.forEachIndexed { index, recipient -> table.addRow(index + 1, recipient) }
        return table.finish()
    }

    private fun writeAttachmentTable(subnodes: Subnodes, attachments: List<WrittenAttachment>) {
        val table = TableWriter(database, TableLayouts.ATTACHMENTS)
        attachments.forEachIndexed { index, attachment ->
            val id = ((FIRST_ATTACHMENT_INDEX + index) shl NODE_TYPE_BITS) or NODE_TYPE_ATTACHMENT
            subnodes.add(id, attachment.content)
            table.addRow(id, attachment.properties.toColumnValues())
        }
        subnodes.add(NODE_ID_ATTACHMENT_TABLE, table.finish())
    }

    private fun writeAttachment(attachment: PreparedAttachment): WrittenAttachment {
        val subnodes = Subnodes(database)
        val message = attachment.message?.let(::write)
        val (data, size, isComplete) = if (message != null) {
            val id = (FIRST_ATTACHMENT_INDEX shl NODE_TYPE_BITS) or NODE_TYPE_MESSAGE
            subnodes.add(id, message.content)
            Triple(objectValue(id, message.size), message.size, message.isComplete)
        } else {
            val inputStream = tryToRead { attachment.attachment.openData() }
            writeFile(subnodes, inputStream)
        }
        val properties = attachment.properties + mapOf(
            PropertyIds.ATTACH_DATA to data,
            PropertyIds.ATTACH_SIZE to intValue(size),
        )
        return WrittenAttachment(database.writeProperties(properties, subnodes), properties, size, isComplete)
    }

    /**
     * Problems with reading a file must not prevent writing the rest of the message.
     */
    private fun writeFile(subnodes: Subnodes, inputStream: InputStream?): Triple<PropertyValue, Int, Boolean> {
        val data = DataWriter(database)
        var smallFile = ByteArray(0)
        var isComplete = inputStream != null
        inputStream?.use {
            do {
                val length = readBlock(inputStream, onFailed = { isComplete = false })
                // A small file is stored together with the properties.
                if (length <= MAX_HEAP_ITEM_SIZE && data.size == 0L) {
                    smallFile = buffer.copyOf(length)
                } else if (length > 0) {
                    data.addBlock(buffer, length)
                }
            } while (length == buffer.size)
        }
        return if (data.size == 0L) {
            Triple(binaryValue(smallFile), smallFile.size, isComplete)
        } else {
            val size = data.size.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            Triple(PropertyValue.Subnode(TYPE_BINARY, subnodes.addData(data.finish())), size, isComplete)
        }
    }

    /**
     * Fills the buffer, unless the end of the file is reached before.
     */
    private fun readBlock(inputStream: InputStream, onFailed: () -> Unit): Int {
        var length = 0
        while (length < buffer.size) {
            val count = tryToRead { inputStream.read(buffer, length, buffer.size - length) }
            if (count == null) onFailed()
            if (count == null || count < 0) break
            length += count
        }
        return length
    }

    private fun <T : Any> tryToRead(read: () -> T?): T? = try {
        read()
    } catch (_: IOException) {
        null
    }

    private fun addSizes(first: Int, second: Int): Int {
        return (first.toLong() + second).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private class PreparedMessage(val message: PstMessage) {
        val properties = message.toProperties()
        val recipients = message.readRecipients().map { it.toProperties() }
        val attachments = message.readAttachments().mapIndexed { index, attachment ->
            PreparedAttachment(attachment, index)
        }
    }

    private class PreparedAttachment(val attachment: PstAttachment, index: Int) {
        val message = attachment.readMessage()?.let(::PreparedMessage)
        val properties = buildMap {
            val name = attachment.name ?: message?.message?.subject?.ifEmpty { null } ?: DEFAULT_MESSAGE_NAME
            put(PropertyIds.ATTACH_NUMBER, intValue(index))
            put(PropertyIds.ATTACH_METHOD, intValue(if (message == null) METHOD_FILE else METHOD_MESSAGE))
            put(PropertyIds.RENDERING_POSITION, intValue(-1))
            put(PropertyIds.DISPLAY_NAME, stringValue(name))
            if (message == null) {
                put(PropertyIds.ATTACH_FILE_NAME, stringValue(name))
                put(PropertyIds.ATTACH_LONG_FILE_NAME, stringValue(name))
                val extension = name.substringAfterLast('.', missingDelimiterValue = "")
                if (extension.isNotEmpty()) put(PropertyIds.ATTACH_EXTENSION, stringValue(".$extension"))
            }
            attachment.mimeType?.let { put(PropertyIds.ATTACH_MIME_TYPE, stringValue(it)) }
            attachment.contentId?.let { put(PropertyIds.ATTACH_CONTENT_ID, stringValue(it)) }
            if (attachment.isInline) {
                put(PropertyIds.ATTACH_FLAGS, intValue(FLAG_REFERENCED_BY_HTML))
                put(PropertyIds.ATTACHMENT_HIDDEN, booleanValue(true))
            }
        }
    }

    private class WrittenAttachment(
        val content: NodeContent,
        val properties: Map<Int, PropertyValue>,
        val size: Int,
        val isComplete: Boolean,
    )
}
