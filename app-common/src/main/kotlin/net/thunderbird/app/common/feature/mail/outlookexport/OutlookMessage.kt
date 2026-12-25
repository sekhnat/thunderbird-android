package net.thunderbird.app.common.feature.mail.outlookexport

import com.fsck.k9.K9
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Importance
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import java.io.ByteArrayOutputStream
import java.io.Closeable
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.library.outlook.pst.PstAddress
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstBody
import net.thunderbird.library.outlook.pst.PstMessage
import net.thunderbird.library.outlook.pst.PstRecipient

private const val IMPORTANCE_LOW = 0
private const val IMPORTANCE_NORMAL = 1
private const val IMPORTANCE_HIGH = 2

/** Only used by this app to continue writing a draft. Lines starting with a space belong to the header, too. */
private val IDENTITY_HEADER_REGEX =
    Regex(
        "^${K9.IDENTITY_HEADER}:.*(\\r?\\n[ \\t].*)*(\\r?\\n|\\z)",
        setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE),
    )

/**
 * Provides a message in the form Outlook stores it.
 *
 * @param depth How many messages this one is nested in.
 */
internal class OutlookMessage(
    private val message: Message,
    private val contentReader: OutlookContentReader,
    override val isDraft: Boolean,
    private val depth: Int = 0,
) : PstMessage, Closeable {
    private val lazyContent = lazy { contentReader.read(message, depth) }
    private val content by lazyContent

    override val messageClass: String get() = content.messageClass

    /** Outlook has no ID that could be used here. The file gets a new one. */
    override val searchKey: ByteArray = ByteArray(0)

    override val subject: String? get() = message.subject

    override val transportHeaders: String by lazy {
        ByteArrayOutputStream().also(message::writeHeaderTo).toByteArray().decodeToString()
            .replace(IDENTITY_HEADER_REGEX, "")
            .trimEnd()
    }

    override val messageId: String? get() = message.messageId
    override val inReplyTo: String? get() = getHeader("In-Reply-To")
    override val references: String? get() = getHeader("References")

    override val sentTime: Long? get() = message.sentDate?.time
    override val receivedTime: Long? get() = message.internalDate?.time ?: sentTime
    override val creationTime: Long? get() = receivedTime

    /** Attached messages have no flags. */
    override val isRead: Boolean get() = depth > 0 || message.isSet(Flag.SEEN)
    override val isFlagged: Boolean get() = message.isSet(Flag.FLAGGED)
    override val isAnswered: Boolean get() = message.isSet(Flag.ANSWERED)
    override val isForwarded: Boolean get() = message.isSet(Flag.FORWARDED)

    override val importance: Int
        get() = when (Importance.of(message)) {
            Importance.LOW -> IMPORTANCE_LOW
            Importance.NORMAL -> IMPORTANCE_NORMAL
            Importance.HIGH -> IMPORTANCE_HIGH
        }

    override val from: PstAddress? get() = message.from.firstOrNull()?.toPstAddress()
    override val sender: PstAddress? get() = message.sender.firstOrNull()?.toPstAddress() ?: from

    override fun readBody(): PstBody = content.body

    override fun readRecipients(): List<PstRecipient> {
        return RECIPIENT_TYPES.flatMap { (type, pstType) ->
            message.getRecipients(type).map { PstRecipient(pstType, it.toPstAddress()) }
        }
    }

    override fun readAttachments(): List<PstAttachment> = content.attachments

    /** Deletes temporary files. */
    override fun close() {
        if (lazyContent.isInitialized()) content.close()
    }

    private fun getHeader(name: String): String? {
        return message.getHeader(name).firstOrNull()?.replace(Regex("\\s+"), " ")?.trim()
    }

    private fun Address.toPstAddress() = PstAddress(
        name = personal?.ifBlank { null },
        emailAddress = address?.ifBlank { null },
    )

    private companion object {
        val RECIPIENT_TYPES = mapOf(
            RecipientType.TO to PstRecipient.Type.TO,
            RecipientType.CC to PstRecipient.Type.CC,
            RecipientType.BCC to PstRecipient.Type.BCC,
        )
    }
}
