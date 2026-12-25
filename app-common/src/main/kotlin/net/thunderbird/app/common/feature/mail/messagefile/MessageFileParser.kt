package net.thunderbird.app.common.feature.mail.messagefile

import com.fsck.k9.mail.Body
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mailstore.MimePartStreamParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.io.SequenceInputStream
import net.thunderbird.app.common.feature.mail.outlookimport.OutlookMessageConverter
import net.thunderbird.app.common.feature.mail.outlookimport.isEmail
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.library.outlook.pst.FileChannelPstSource
import net.thunderbird.library.outlook.pst.MsgFile

/** The first bytes of files that are used by Outlook and other programs of Microsoft. */
@Suppress("MagicNumber")
private val COMPOUND_FILE_SIGNATURE = intArrayOf(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1)

/** Every message has at least one of these. Otherwise the file contains something else. */
private val MESSAGE_HEADERS = listOf("From", "To", "Cc", "Subject", "Date", "Message-ID", "Received", "MIME-Version")

/** Separates messages in some kinds of files. Not a header, because there is no colon. */
private const val MBOX_SEPARATOR = "From "
private const val BYTE_ORDER_MARK = "\u00EF\u00BB\u00BF"
private const val MAX_BEGINNING_SIZE = 4096

private const val MAX_PART_COUNT = 5_000
private const val MAX_DEPTH = 50

internal class NotAMessageException : Exception()

/**
 * Reads messages in the format of the internet (.eml), or the one of Outlook (.msg). The name of the file doesn't
 * matter, because it can't be relied on.
 */
internal class MessageFileParser(
    private val messageConverter: OutlookMessageConverter,
    private val logger: Logger,
) {
    /**
     * @param directory Used for the contents of the message, which are needed as long as the message is used.
     * @throws NotAMessageException if the file contains something else.
     * @throws MessagingException if the file is damaged.
     */
    fun parse(file: File, directory: File): MimeMessage {
        val isOutlookFile = file.inputStream().use { inputStream ->
            COMPOUND_FILE_SIGNATURE.all { it == inputStream.read() }
        }
        val messageFile = if (isOutlookFile) convertOutlookFile(file, directory) else file
        val message = messageFile.inputStream().buffered().use { parseMessage(it, directory) }
        if (MESSAGE_HEADERS.none { message.getHeader(it).isNotEmpty() }) throw NotAMessageException()

        checkStructure(message)
        return message
    }

    private fun convertOutlookFile(file: File, directory: File): File {
        val result = File(directory, "converted")
        RandomAccessFile(file, "r").use { randomAccessFile ->
            MsgFile.open(FileChannelPstSource(randomAccessFile.channel)).use { msgFile ->
                if (!msgFile.message.isEmail) throw NotAMessageException()

                messageConverter.convert(msgFile.message).use { convertedMessage ->
                    result.outputStream().buffered().use(convertedMessage.message::writeTo)
                }
            }
        }
        return result
    }

    /**
     * The parser can only create a complete message if it is a part of something else.
     */
    private fun parseMessage(inputStream: BufferedInputStream, directory: File): MimeMessage {
        skipBeginning(inputStream)
        val container = SequenceInputStream("Content-Type: message/rfc822\r\n\r\n".byteInputStream(), inputStream)
        val part = try {
            MimePartStreamParser.parse({ File.createTempFile("part", null, directory) }, container, logger)
        } catch (e: StackOverflowError) {
            throw MessagingException("Too many nested parts", e)
        }
        return part.body as? MimeMessage ?: throw NotAMessageException()
    }

    /**
     * Some programs add something before the first header.
     */
    private fun skipBeginning(inputStream: InputStream) {
        inputStream.mark(MAX_BEGINNING_SIZE)
        val buffer = ByteArray(MAX_BEGINNING_SIZE)
        val length = inputStream.read(buffer).coerceAtLeast(0)
        val beginning = String(buffer, 0, length, Charsets.ISO_8859_1)
        var start = if (beginning.startsWith(BYTE_ORDER_MARK)) BYTE_ORDER_MARK.length else 0
        while (start < length && beginning[start].isWhitespace()) start++
        if (beginning.startsWith(MBOX_SEPARATOR, start)) {
            start = beginning.indexOf('\n', start) + 1
        }
        inputStream.reset()
        inputStream.skip(start.toLong())
    }

    /**
     * Everything that uses the message calls itself for nested parts.
     */
    private fun checkStructure(message: MimeMessage) {
        var parts: List<Part> = listOf(message)
        var partCount = 0
        var depth = 0
        while (parts.isNotEmpty()) {
            partCount += parts.size
            if (partCount > MAX_PART_COUNT || ++depth > MAX_DEPTH) throw MessagingException("Too many parts")
            parts = parts.flatMap { it.body.children }
        }
    }

    private val Body?.children: List<Part>
        get() = when (this) {
            is Multipart -> bodyParts
            is Part -> listOf(this)
            else -> emptyList()
        }
}
