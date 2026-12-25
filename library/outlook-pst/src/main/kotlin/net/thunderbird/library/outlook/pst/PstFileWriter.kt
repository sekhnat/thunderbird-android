package net.thunderbird.library.outlook.pst

import java.nio.ByteBuffer
import java.util.UUID
import net.thunderbird.library.outlook.pst.internal.writer.MessageWriter
import net.thunderbird.library.outlook.pst.internal.writer.MessagingWriter
import net.thunderbird.library.outlook.pst.internal.writer.NodeDatabaseWriter

/**
 * Creates a file that can be opened with Microsoft Outlook 2003 and newer versions.
 *
 * Messages are written immediately, so only little memory is needed. The file can't be used before [finish] was called.
 *
 * @param name Displayed by Outlook in the list of folders.
 * @param id Identifies the file. It must have 16 bytes.
 */
class PstFileWriter(target: PstTarget, name: String, id: ByteArray = createId()) {
    private val database = NodeDatabaseWriter(target)
    private val messageWriter = MessageWriter(database)
    private val messagingWriter = MessagingWriter(database, name, id)

    /** The number of bytes that were written so far. */
    val size: Long get() = database.size

    /**
     * Adds a folder, and returns its ID.
     *
     * @param parentId The ID of the parent folder, or `null` to add a folder at the top level.
     */
    fun addFolder(name: String, parentId: Int? = null): Int = messagingWriter.addFolder(name, parentId)

    /**
     * Adds a message. If it can't be read, the file isn't changed, and more messages can be added.
     *
     * @return `false` if the contents of an attachment couldn't be read. The remaining parts were added.
     */
    fun addMessage(folderId: Int, message: PstMessage): Boolean {
        val writtenMessage = messageWriter.write(message)
        messagingWriter.addMessage(folderId, writtenMessage, message.isRead)
        return writtenMessage.isComplete
    }

    /**
     * Writes everything that is still missing.
     */
    fun finish() = messagingWriter.finish()
}

private const val ID_SIZE = 16

private fun createId(): ByteArray {
    val uuid = UUID.randomUUID()
    return ByteBuffer.allocate(ID_SIZE).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()
}
