package net.thunderbird.app.common.feature.mail.outlookimport

import com.fsck.k9.helper.MimeTypeUtil
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Body
import com.fsck.k9.mail.BodyPart
import com.fsck.k9.mail.BoundaryGenerator
import com.fsck.k9.mail.MimeType.Companion.toMimeTypeOrNull
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.internet.AddressHeaderBuilder
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.internet.Headers
import com.fsck.k9.mail.internet.MimeBodyPart
import com.fsck.k9.mail.internet.MimeHeader
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeMessageHelper
import com.fsck.k9.mail.internet.MimeMultipart
import com.fsck.k9.mail.internet.TextBody
import java.io.Closeable
import java.io.InputStream
import java.util.Date
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.library.outlook.pst.PstAddress
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstBody
import net.thunderbird.library.outlook.pst.PstMessage
import net.thunderbird.library.outlook.pst.PstRecipient
import org.apache.james.mime4j.codec.Base64OutputStream
import org.apache.james.mime4j.util.MimeUtil

private const val DEFAULT_MIME_TYPE = "application/octet-stream"
private const val DEFAULT_ATTACHMENT_NAME = "attachment"
private const val SIGNED_MESSAGE_CLASS = "IPM.Note.SMIME.MultipartSigned"

/** Used if only the name is known. Such an address never exists. */
private const val UNKNOWN_ADDRESS = "unknown@outlook.invalid"

private const val IMPORTANCE_HIGH = 2
private const val IMPORTANCE_LOW = 0

private val LINE_BREAK_REGEX = Regex("[\\r\\n]+[ \\t]*")
private val CONTROL_CHARACTER_REGEX = Regex("\\p{Cntrl}+")

/** Describe the structure of the original message, which isn't available anymore. */
private val CONTENT_HEADERS = listOf(
    MimeHeader.HEADER_CONTENT_TYPE,
    MimeHeader.HEADER_CONTENT_TRANSFER_ENCODING,
    MimeHeader.HEADER_CONTENT_DISPOSITION,
    MimeHeader.HEADER_CONTENT_ID,
)

/**
 * @property message The converted message. It uses temporary files that are deleted when closing this object.
 */
internal class ConvertedMessage(val message: MimeMessage, private val files: List<BinaryTempFileBody>) : Closeable {
    override fun close() = files.forEach { it.file?.delete() }
}

/**
 * Outlook doesn't store the original message, but only its parts. This puts them together again.
 */
internal class OutlookMessageConverter(
    private val logger: Logger,
    private val getMimeTypeByExtension: (String) -> String = MimeTypeUtil::getMimeTypeByExtension,
) {
    fun convert(pstMessage: PstMessage): ConvertedMessage {
        val conversion = Conversion()
        var isSuccessful = false
        return try {
            ConvertedMessage(conversion.convert(pstMessage), conversion.files).also { isSuccessful = true }
        } finally {
            if (!isSuccessful) conversion.files.forEach { it.file?.delete() }
        }
    }

    @Suppress("TooManyFunctions")
    private inner class Conversion {
        val files = mutableListOf<BinaryTempFileBody>()

        fun convert(pstMessage: PstMessage): MimeMessage {
            val attachments = pstMessage.readAttachments()
            val message = createMessageWithHeaders(pstMessage)
            val signedContent = if (pstMessage.messageClass.startsWith(SIGNED_MESSAGE_CLASS, ignoreCase = true)) {
                attachments.singleOrNull()?.openData()?.use(::parseSignedContent)
            } else {
                null
            }

            if (signedContent != null) {
                message.body = signedContent.body
                message.setHeader(MimeHeader.HEADER_CONTENT_TYPE, signedContent.contentType)
            } else {
                setContent(message, pstMessage.readBody(), attachments)
            }
            setFlags(message, pstMessage)
            return message
        }

        private fun createMessageWithHeaders(pstMessage: PstMessage): MimeMessage {
            val message = MimeMessage.parseMimeMessage(
                pstMessage.transportHeaders.orEmpty().trimStart().plus("\r\n\r\n").byteInputStream(),
                false,
                logger,
            )
            collectFiles(message.body)
            CONTENT_HEADERS.forEach(message::removeHeader)

            // The header is missing for sent messages.
            if (message.from.isEmpty()) {
                (pstMessage.from ?: pstMessage.sender)?.let { message.setFrom(it.toAddress()) }
            }
            if (message.subject == null) pstMessage.subject?.let { message.subject = it.removeControlCharacters() }
            addRecipients(message, pstMessage)
            addMissingHeader(message, "Message-ID", pstMessage.messageId)
            addMissingHeader(message, "In-Reply-To", pstMessage.inReplyTo)
            addMissingHeader(message, "References", pstMessage.references)
            addImportance(message, pstMessage)
            addDates(message, pstMessage)
            return message
        }

        private fun addRecipients(message: MimeMessage, pstMessage: PstMessage) {
            val recipients = pstMessage.readRecipients().groupBy({ it.type }, { it.address.toAddress() })
            for ((type, headerName) in RECIPIENT_HEADERS) {
                val addresses = recipients[type] ?: continue
                if (message.getHeader(headerName).isEmpty()) {
                    message.setHeader(headerName, AddressHeaderBuilder.createHeaderValue(addresses.toTypedArray()))
                }
            }
        }

        private fun addMissingHeader(message: MimeMessage, name: String, value: String?) {
            val cleanValue = value?.replace(LINE_BREAK_REGEX, " ")?.removeControlCharacters()?.trim()
            if (!cleanValue.isNullOrEmpty() && message.getHeader(name).isEmpty()) message.setHeader(name, cleanValue)
        }

        private fun addImportance(message: MimeMessage, pstMessage: PstMessage) {
            val importance = when (pstMessage.importance) {
                IMPORTANCE_HIGH -> "high"
                IMPORTANCE_LOW -> "low"
                else -> null
            }
            addMissingHeader(message, "Importance", importance)
        }

        private fun addDates(message: MimeMessage, pstMessage: PstMessage) {
            val sentTime = pstMessage.sentTime ?: pstMessage.receivedTime ?: pstMessage.creationTime
            if (message.sentDate == null) message.setSentDate(Date(sentTime ?: 0), false)
            message.internalDate = Date(pstMessage.receivedTime ?: message.sentDate.time)
        }

        private fun setFlags(message: MimeMessage, pstMessage: PstMessage) {
            message.setFlag(Flag.SEEN, pstMessage.isRead)
            message.setFlag(Flag.FLAGGED, pstMessage.isFlagged)
            message.setFlag(Flag.ANSWERED, pstMessage.isAnswered)
            message.setFlag(Flag.FORWARDED, pstMessage.isForwarded)
        }

        private fun setContent(message: MimeMessage, body: PstBody, attachments: List<PstAttachment>) {
            val (inlineAttachments, otherAttachments) = attachments.partition { it.isUsedBy(body.html) }
            val text = createTextPart(body)
            val textWithImages = if (inlineAttachments.isEmpty()) {
                text
            } else {
                createMultipart("related", listOf(text) + inlineAttachments.map { createPart(it, isInline = true) })
            }
            val content = if (otherAttachments.isEmpty()) {
                textWithImages
            } else {
                createMultipart("mixed", listOf(textWithImages) + otherAttachments.map { createPart(it) })
            }

            message.setHeader(MimeHeader.HEADER_CONTENT_TYPE, content.contentType)
            MimeMessageHelper.setBody(message, content.body)
        }

        private fun createTextPart(body: PstBody): BodyPart {
            val textPart = MimeBodyPart.create(TextBody(body.text.orEmpty()), "text/plain")
            val htmlPart = body.html?.let { MimeBodyPart.create(TextBody(it), "text/html") }
            return when {
                htmlPart == null -> textPart
                body.text == null -> htmlPart
                else -> createMultipart("alternative", listOf(textPart, htmlPart))
            }
        }

        private fun createMultipart(subType: String, parts: List<BodyPart>): BodyPart {
            val multipart = MimeMultipart("multipart/$subType", BoundaryGenerator.getInstance().generateBoundary())
            parts.forEach(multipart::addBodyPart)
            return MimeBodyPart.create(multipart)
        }

        private fun createPart(attachment: PstAttachment, isInline: Boolean = false): BodyPart {
            val attachedMessage = attachment.readMessage()
            val name = attachment.name?.removeControlCharacters()?.ifBlank { null } ?: DEFAULT_ATTACHMENT_NAME
            val linkedPath = attachment.linkedPath
            return when {
                attachedMessage != null -> createMessagePart(attachedMessage)
                linkedPath != null -> createLinkPart(name, linkedPath)
                else -> createFilePart(attachment, name, isInline)
            }
        }

        /** Not marked as an attachment, so that it's displayed below the text. */
        private fun createMessagePart(attachedMessage: PstMessage): BodyPart {
            return MimeBodyPart.create(convert(attachedMessage), "message/rfc822")
        }

        /** The file isn't part of the message. */
        private fun createLinkPart(name: String, path: String): BodyPart {
            return createAttachmentPart(TextBody(path), "text/plain", "$name.txt")
        }

        private fun createFilePart(attachment: PstAttachment, name: String, isInline: Boolean): BodyPart {
            val body = BinaryTempFileBody(MimeUtil.ENC_BASE64, logger).also(files::add)
            body.outputStream.buffered().use { fileOutput ->
                // Closing this stream doesn't close the other one.
                Base64OutputStream(fileOutput).use { output ->
                    attachment.openData()?.use { it.copyTo(output) }
                }
            }
            return createAttachmentPart(body, getMimeType(attachment, name), name, isInline).apply {
                attachment.contentId?.takeIf { isInline }?.let {
                    setHeader(MimeHeader.HEADER_CONTENT_ID, "<${it.removeControlCharacters()}>")
                }
            }
        }

        private fun createAttachmentPart(
            body: Body,
            mimeType: String,
            name: String,
            isInline: Boolean = false,
        ): BodyPart = MimeBodyPart.create(body, Headers.contentType(mimeType, name)).apply {
            val disposition = if (isInline) "inline" else "attachment"
            setHeader(MimeHeader.HEADER_CONTENT_DISPOSITION, Headers.contentDisposition(disposition, name))
        }

        private fun getMimeType(attachment: PstAttachment, name: String): String {
            val mimeType = attachment.mimeType.toMimeTypeOrNull()?.toString()
                ?: getMimeTypeByExtension(name)
            // The content isn't in the format that is expected for these types.
            val isContainer = mimeType.startsWith("multipart/") || mimeType.startsWith("message/")
            return if (isContainer) DEFAULT_MIME_TYPE else mimeType
        }

        /**
         * Signed messages are stored unchanged, because modifying them would invalidate the signature.
         */
        private fun parseSignedContent(inputStream: InputStream): MimeMessage? {
            val content = inputStream.readBytes()
            val start = content.decodeToString(endIndex = minOf(content.size, MAX_BOUNDARY_SIZE)).trimStart()
            val header = if (start.startsWith("--")) {
                val boundary = start.lineSequence().first().drop(2).trim()
                "Content-Type: ${Headers.contentTypeForMultipart("multipart/signed", boundary)}\r\n\r\n"
            } else {
                ""
            }

            val message = MimeMessage.parseMimeMessage((header.toByteArray() + content).inputStream(), false, logger)
            collectFiles(message.body)
            return message.takeIf { ((it.body as? Multipart)?.count ?: 0) > 0 }
        }

        private fun collectFiles(body: Body?) {
            when (body) {
                is BinaryTempFileBody -> files += body
                is Multipart -> body.bodyParts.forEach { collectFiles(it.body) }
            }
        }
    }

    private fun PstAttachment.isUsedBy(html: String?): Boolean {
        val contentId = contentId ?: return false
        return html != null && !isMessage && html.contains("cid:$contentId", ignoreCase = true)
    }

    private fun PstAddress.toAddress() = Address(
        address = emailAddress?.removeControlCharacters() ?: UNKNOWN_ADDRESS,
        personal = name?.removeControlCharacters(),
        parse = false,
    )

    private fun String.removeControlCharacters() = replace(CONTROL_CHARACTER_REGEX, " ")

    private companion object {
        /** Boundaries have at most 70 characters. */
        const val MAX_BOUNDARY_SIZE = 200

        val RECIPIENT_HEADERS = mapOf(
            PstRecipient.Type.TO to "To",
            PstRecipient.Type.CC to "Cc",
            PstRecipient.Type.BCC to "Bcc",
        )
    }
}
