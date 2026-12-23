package net.thunderbird.library.outlook.pst

/**
 * A message, or another kind of item stored in a folder. Times are in milliseconds since January 1, 1970.
 *
 * Accessing damaged parts throws a [PstException].
 */
interface PstMessage {
    /** The type of the item. For emails, it is "IPM.Note" or starts with "IPM.Note.". */
    val messageClass: String

    /** Stays the same when the message is copied. */
    val searchKey: ByteArray

    val subject: String?

    /** The header received from the mail server. It doesn't exist for messages sent by the user. */
    val transportHeaders: String?

    val messageId: String?
    val inReplyTo: String?
    val references: String?

    val sentTime: Long?
    val receivedTime: Long?
    val creationTime: Long?

    val isRead: Boolean
    val isDraft: Boolean
    val isFlagged: Boolean
    val isAnswered: Boolean
    val isForwarded: Boolean

    /** `0` is low, `1` is normal, and `2` is high. */
    val importance: Int

    /** The author of the message. */
    val from: PstAddress?

    /** The mailbox that sent the message. Usually the same as [from]. */
    val sender: PstAddress?

    fun readBody(): PstBody

    fun readRecipients(): List<PstRecipient>

    fun readAttachments(): List<PstAttachment>
}
