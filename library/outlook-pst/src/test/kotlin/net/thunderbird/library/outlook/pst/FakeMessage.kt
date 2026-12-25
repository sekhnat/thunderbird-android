package net.thunderbird.library.outlook.pst

import java.io.InputStream

internal class FakeMessage(
    override val messageClass: String = "",
    override val searchKey: ByteArray = ByteArray(0),
    override val subject: String? = null,
    override val transportHeaders: String? = null,
    override val messageId: String? = null,
    override val inReplyTo: String? = null,
    override val references: String? = null,
    override val sentTime: Long? = null,
    override val receivedTime: Long? = null,
    override val creationTime: Long? = null,
    override val isRead: Boolean = false,
    override val isDraft: Boolean = false,
    override val isFlagged: Boolean = false,
    override val isAnswered: Boolean = false,
    override val isForwarded: Boolean = false,
    override val importance: Int = 1,
    override val from: PstAddress? = null,
    override val sender: PstAddress? = from,
    private val body: PstBody = PstBody(text = null, html = null),
    private val recipients: List<PstRecipient> = emptyList(),
    private val attachments: List<PstAttachment> = emptyList(),
) : PstMessage {
    override fun readBody() = body
    override fun readRecipients() = recipients
    override fun readAttachments() = attachments
}

internal class FakeAttachment(
    override val name: String?,
    override val mimeType: String? = "application/octet-stream",
    override val contentId: String? = null,
    override val isInline: Boolean = false,
    private val message: PstMessage? = null,
    private val data: ByteArray = ByteArray(0),
    private val inputStream: () -> InputStream = { data.inputStream() },
) : PstAttachment {
    override val linkedPath: String? = null
    override val isMessage: Boolean = message != null

    override fun openData(): InputStream = inputStream()
    override fun readMessage(): PstMessage? = message
}

internal fun createData(size: Int) = ByteArray(size) { (it * 31 + it / 256).toByte() }

/**
 * Provides data that is different for each block of a file.
 */
internal class PatternInputStream(private val size: Long) : InputStream() {
    private var position = 0L

    override fun read(): Int = if (position == size) -1 else getValue(position++).toInt() and 0xFF

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = minOf(length.toLong(), size - position).toInt()
        if (count == 0) return if (length == 0) 0 else -1
        for (index in 0 until count) buffer[offset + index] = getValue(position + index)
        position += count
        return count
    }

    private fun getValue(position: Long): Byte = (position xor (position shr 10)).toByte()
}

internal fun InputStream.isSameAs(other: InputStream): Boolean {
    val buffer = ByteArray(65_536)
    val otherBuffer = ByteArray(65_536)
    while (true) {
        val count = readNBytes(buffer, 0, buffer.size)
        val otherCount = other.readNBytes(otherBuffer, 0, otherBuffer.size)
        if (count != otherCount || !buffer.contentEquals(otherBuffer)) return false
        if (count == 0) return true
    }
}

internal class InMemoryPstTarget : PstTarget {
    private var content = ByteArray(0)
    private var size = 0

    override fun write(position: Long, buffer: ByteArray, length: Int) {
        val end = position.toInt() + length
        if (end > content.size) content = content.copyOf(maxOf(end, content.size * 2))
        buffer.copyInto(content, position.toInt(), 0, length)
        size = maxOf(size, end)
    }

    fun toByteArray(): ByteArray = content.copyOf(size)

    fun open(): PstFile {
        val bytes = toByteArray()
        val source = object : PstSource {
            override val size: Long = bytes.size.toLong()

            override fun read(position: Long, buffer: ByteArray, length: Int): Int {
                val count = minOf(length, bytes.size - position.toInt()).coerceAtLeast(0)
                bytes.copyInto(buffer, 0, position.toInt(), position.toInt() + count)
                return count
            }

            override fun close() = Unit
        }
        return PstFile.open(source)
    }
}
