package net.thunderbird.app.common.feature.mail.outlookexport

import com.fsck.k9.helper.MimeTypeUtil
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.MessageExtractor
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeUtility
import com.fsck.k9.mail.internet.deleteTemporaryFiles
import com.fsck.k9.message.html.HtmlConverter
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstBody
import net.thunderbird.library.outlook.pst.PstMessage

private const val TAG = "OutlookContentReader"

private const val CLASS_MESSAGE = "IPM.Note"
private const val CLASS_ENCRYPTED = "IPM.Note.SMIME"
private const val CLASS_SIGNED = "IPM.Note.SMIME.MultipartSigned"
private const val SMIME_FILE_NAME = "smime.p7m"
private const val SMIME_PROTOCOL = "pkcs7-signature"
private val ENCRYPTED_TYPES = listOf("application/pkcs7-mime", "application/x-pkcs7-mime")

/** Attached messages that are nested deeper are stored as files. The limit is lower than the one for reading them. */
private const val MAX_DEPTH = 10

private const val DEFAULT_FILE_NAME = "attachment"

/** The text is always stored as UTF-8. */
private val CHARSET_REGEX = Regex("(<meta\\b[^>]*\\bcharset\\s*=\\s*[\"']?)[\\w.:-]+", RegexOption.IGNORE_CASE)

/**
 * @property parsedMessages Messages with temporary files.
 */
internal class OutlookContent(
    val messageClass: String,
    val body: PstBody,
    val attachments: List<PstAttachment>,
    private val parsedMessages: List<Message> = emptyList(),
) : Closeable {
    override fun close() {
        parsedMessages.forEach { it.deleteTemporaryFiles() }
        attachments.forEach { attachment -> (attachment.readMessage() as? Closeable)?.close() }
    }
}

/**
 * Outlook doesn't store the parts of a message as a tree, but only one text and a list of attachments.
 */
internal class OutlookContentReader(private val messageExtractor: MessageExtractor, private val logger: Logger) {
    fun read(message: Message, depth: Int): OutlookContent = when {
        message.isSmimeSigned -> OutlookContent(
            messageClass = CLASS_SIGNED,
            body = readContent(message, depth).body,
            attachments = listOf(SignedContent(message)),
        )

        ENCRYPTED_TYPES.any { message.isMimeType(it) } -> OutlookContent(
            messageClass = CLASS_ENCRYPTED,
            body = PstBody(text = null, html = null),
            attachments = listOf(FileAttachment(message, name = SMIME_FILE_NAME, html = null)),
        )

        else -> readContent(message, depth)
    }

    private fun readContent(message: Message, depth: Int): OutlookContent {
        val collector = Collector(depth).apply { add(message) }
        val body = collector.createBody()
        return OutlookContent(
            messageClass = CLASS_MESSAGE,
            body = body,
            attachments = collector.attachments.map { attachment ->
                when (attachment) {
                    is Message -> MessageAttachment(OutlookMessage(attachment, this, isDraft = false, depth + 1))
                    else -> FileAttachment(attachment, attachment.fileName, body.html)
                }
            },
            parsedMessages = collector.parsedMessages,
        )
    }

    /** One of them can be missing. Otherwise, both have the same content. */
    private class Text(val plain: String?, val html: String?)

    private inner class Collector(private val depth: Int) {
        private val texts = mutableListOf<Text>()
        val attachments = mutableListOf<Part>()
        val parsedMessages = mutableListOf<Message>()

        fun add(part: Part) {
            val body = part.body
            when {
                body is Multipart && part.isMimeType("multipart/alternative") -> addAlternative(body)
                body is Multipart -> body.bodyParts.forEach(::add)
                part.isMimeType("message/rfc822") -> addMessage(part)
                part.isText("text/plain") -> texts += Text(messageExtractor.getTextFromPart(part), html = null)
                part.isText("text/html") -> texts += Text(plain = null, messageExtractor.getTextFromPart(part))
                else -> attachments += part
            }
        }

        /** The last alternative is the best one. */
        private fun addAlternative(multipart: Multipart) {
            val alternatives = multipart.bodyParts.map { part -> Collector(depth).apply { add(part) } }
            alternatives.forEach { alternative ->
                attachments += alternative.attachments
                parsedMessages += alternative.parsedMessages
            }
            val bodies = alternatives.map { it.createBody() }
            texts += Text(
                plain = bodies.firstOrNull { it.text != null && it.html == null }?.text,
                html = bodies.lastOrNull { it.html != null }?.html,
            )
        }

        private fun addMessage(part: Part) {
            val message = if (depth < MAX_DEPTH) part.body as? Message ?: parseMessage(part) else null
            attachments += message ?: part
        }

        private fun parseMessage(part: Part): Message? = try {
            part.openData()?.use { MimeMessage.parseMimeMessage(it, true, logger) }?.also { parsedMessages += it }
        } catch (e: IOException) {
            logger.warn(TAG, e) { "Failed to read an attached message" }
            null
        } catch (e: MessagingException) {
            logger.warn(TAG, e) { "Failed to read an attached message" }
            null
        }

        fun createBody(): PstBody {
            val usedTexts = texts.filter { it.plain != null || it.html != null }
            val html = if (usedTexts.any { it.html != null }) {
                usedTexts.joinToString("\n") { it.html ?: HtmlConverter.textToHtmlFragment(it.plain.orEmpty()) }
            } else {
                null
            }
            val plain = if (usedTexts.isNotEmpty() && usedTexts.all { it.plain != null }) {
                usedTexts.joinToString("\r\n\r\n") { it.plain.orEmpty() }
            } else {
                null
            }
            return PstBody(text = plain, html = html?.replace(CHARSET_REGEX, "$1utf-8"))
        }
    }

    private inner class FileAttachment(
        private val part: Part,
        override val name: String?,
        html: String?,
    ) : PstAttachment {
        override val mimeType: String? = part.mimeType
        override val contentId: String? = part.contentId
        override val isInline: Boolean = contentId != null && html != null && html.contains("cid:$contentId")
        override val linkedPath: String? = null
        override val isMessage: Boolean = false

        override fun openData(): InputStream? = part.openData()

        override fun readMessage(): PstMessage? = null
    }

    /**
     * The content must not be modified, because that would invalidate the signature.
     */
    private class SignedContent(private val message: Message) : PstAttachment {
        override val name: String = SMIME_FILE_NAME
        override val mimeType: String = "multipart/signed"
        override val contentId: String? = null
        override val isInline: Boolean = false
        override val linkedPath: String? = null
        override val isMessage: Boolean = false

        override fun openData(): InputStream? = message.body?.let { body ->
            val content = ByteArrayOutputStream()
            content.write("MIME-Version: 1.0\r\nContent-Type: ${message.contentType}\r\n\r\n".toByteArray())
            wrapExceptions { body.writeTo(content) }
            content.toByteArray().inputStream()
        }

        override fun readMessage(): PstMessage? = null
    }

    private class MessageAttachment(private val message: PstMessage) : PstAttachment {
        override val name: String? = message.subject
        override val mimeType: String? = null
        override val contentId: String? = null
        override val isInline: Boolean = false
        override val linkedPath: String? = null
        override val isMessage: Boolean = true

        override fun openData(): InputStream? = null

        override fun readMessage(): PstMessage = message
    }

    private fun Part.openData(): InputStream? {
        return body?.let { body -> SafeInputStream(wrapExceptions { MimeUtility.decodeBody(body, logger) }) }
    }

    private val Part.fileName: String
        get() = MimeUtility.getHeaderParameter(disposition, "filename")
            ?: MimeUtility.getHeaderParameter(contentType, "name")
            ?: "$DEFAULT_FILE_NAME${getExtension()}"

    private fun Part.getExtension(): String {
        val extension = if (isMimeType("message/rfc822")) "eml" else MimeTypeUtil.getExtensionByMimeType(mimeType)
        return if (extension == null) "" else ".$extension"
    }

    private fun Part.isText(mimeType: String): Boolean {
        val isAttachment = MimeUtility.getHeaderParameter(disposition, null).equals("attachment", ignoreCase = true)
        return isMimeType(mimeType) && !isAttachment
    }

    private val Message.isSmimeSigned: Boolean
        get() = body is Multipart && isMimeType("multipart/signed") &&
            MimeUtility.getHeaderParameter(
                contentType,
                "protocol",
            ).orEmpty().contains(SMIME_PROTOCOL, ignoreCase = true)
}

/**
 * Writing a message only handles [IOException]. A problem with one attachment must not stop the export.
 */
@Suppress("TooGenericExceptionCaught")
private inline fun <T> wrapExceptions(block: () -> T): T = try {
    block()
} catch (e: MessagingException) {
    throw IOException(e)
} catch (e: RuntimeException) {
    throw IOException(e)
}

private class SafeInputStream(private val inputStream: InputStream) : InputStream() {
    override fun read(): Int = wrapExceptions { inputStream.read() }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return wrapExceptions { inputStream.read(buffer, offset, length) }
    }

    override fun close() = inputStream.close()
}
