package net.thunderbird.library.outlook.pst.internal.writer

import java.security.MessageDigest
import net.thunderbird.library.outlook.pst.PstMessage
import net.thunderbird.library.outlook.pst.PstRecipient

private const val FLAG_READ = 0x1
private const val FLAG_UNSENT = 0x8
private const val FLAG_HAS_ATTACHMENTS = 0x10

private const val FLAG_STATUS_FLAGGED = 2
private const val FOLLOW_UP_ICON_RED = 6

private const val VERB_REPLY = 102
private const val VERB_FORWARD = 104
private const val ICON_REPLIED = 0x105
private const val ICON_FORWARDED = 0x106

private const val NATIVE_BODY_TEXT = 1
private const val NATIVE_BODY_HTML = 3
private const val CODEPAGE_UTF_8 = 65001

private const val DEFAULT_MESSAGE_CLASS = "IPM.Note"
private const val IMPORTANCE_NORMAL = 1
private const val SEARCH_KEY_SIZE = 16

/** Tells that the next character contains the length of the prefix. */
private const val SUBJECT_PREFIX_MARKER = '\u0001'

/** For example "Re: ". See [MS-PST] section 2.5.3.1.1.2. */
private val SUBJECT_PREFIX_REGEX = Regex("^[^\\s\\d:]{1,3}: *")

/** Outlook doesn't display more than that in the list of messages. */
private const val MAX_COLUMN_LENGTH = 255

internal val PstMessage.bestTime: Long get() = receivedTime ?: sentTime ?: creationTime ?: 0

/**
 * Reads everything except for the attachments.
 */
internal fun PstMessage.toProperties(): Map<Int, PropertyValue> {
    val recipients = readRecipients()
    return buildMap {
        put(PropertyIds.MESSAGE_CLASS, stringValue(messageClass.ifEmpty { DEFAULT_MESSAGE_CLASS }))
        put(PropertyIds.IMPORTANCE, intValue(importance))
        put(PropertyIds.PRIORITY, intValue(importance - IMPORTANCE_NORMAL))
        put(PropertyIds.SENSITIVITY, intValue(0))
        put(PropertyIds.MESSAGE_STATUS, intValue(0))
        putSubject(subject.orEmpty())
        putString(PropertyIds.TRANSPORT_HEADERS, transportHeaders)
        putString(PropertyIds.INTERNET_MESSAGE_ID, messageId)
        putString(PropertyIds.REFERENCES, references)
        putString(PropertyIds.IN_REPLY_TO, inReplyTo)

        from?.let { putAll(it.toRepresentingProperties()) }
        (sender ?: from)?.let { putAll(it.toSenderProperties()) }
        put(PropertyIds.DISPLAY_TO, stringValue(recipients.getDisplayNames(PstRecipient.Type.TO)))
        put(PropertyIds.DISPLAY_CC, stringValue(recipients.getDisplayNames(PstRecipient.Type.CC)))
        put(PropertyIds.DISPLAY_BCC, stringValue(recipients.getDisplayNames(PstRecipient.Type.BCC)))

        put(PropertyIds.CLIENT_SUBMIT_TIME, timeValue(sentTime ?: bestTime))
        put(PropertyIds.DELIVERY_TIME, timeValue(bestTime))
        put(PropertyIds.CREATION_TIME, timeValue(creationTime ?: bestTime))
        put(PropertyIds.MODIFICATION_TIME, timeValue(bestTime))
        putMarks(this@toProperties)
        putBody(this@toProperties)
        put(PropertyIds.SEARCH_KEY, binaryValue(createSearchKey(this@toProperties)))
    }
}

/**
 * Selects and shortens the properties that are part of the list of messages.
 */
internal fun Map<Int, PropertyValue>.toColumnValues(): Map<Int, PropertyValue> = mapValues { (_, property) ->
    val maxSize = MAX_COLUMN_LENGTH * Char.SIZE_BYTES
    if (property is PropertyValue.Data && property.value.size > maxSize) {
        PropertyValue.Data(property.type, property.value.copyOf(maxSize))
    } else {
        property
    }
}

internal fun PstMessage.getFlags(hasAttachments: Boolean): Int {
    return (if (isRead) FLAG_READ else 0) or
        (if (isDraft) FLAG_UNSENT else 0) or
        (if (hasAttachments) FLAG_HAS_ATTACHMENTS else 0)
}

private fun MutableMap<Int, PropertyValue>.putString(id: Int, value: String?) {
    if (!value.isNullOrEmpty()) put(id, stringValue(value))
}

private fun MutableMap<Int, PropertyValue>.putSubject(subject: String) {
    val prefix = SUBJECT_PREFIX_REGEX.find(subject)?.value.orEmpty()
    val encodedPrefix = if (prefix.isEmpty()) "" else "$SUBJECT_PREFIX_MARKER${(prefix.length + 1).toChar()}"
    put(PropertyIds.SUBJECT, stringValue(encodedPrefix + subject))
    put(PropertyIds.CONVERSATION_TOPIC, stringValue(subject.drop(prefix.length)))
}

private fun MutableMap<Int, PropertyValue>.putMarks(message: PstMessage) {
    if (message.isFlagged) {
        put(PropertyIds.FLAG_STATUS, intValue(FLAG_STATUS_FLAGGED))
        put(PropertyIds.FOLLOW_UP_ICON, intValue(FOLLOW_UP_ICON_RED))
    }
    if (message.isAnswered || message.isForwarded) {
        put(PropertyIds.LAST_VERB, intValue(if (message.isAnswered) VERB_REPLY else VERB_FORWARD))
        put(PropertyIds.LAST_VERB_TIME, timeValue(message.bestTime))
        put(PropertyIds.ICON_INDEX, intValue(if (message.isAnswered) ICON_REPLIED else ICON_FORWARDED))
    }
}

private fun MutableMap<Int, PropertyValue>.putBody(message: PstMessage) {
    val body = message.readBody()
    putString(PropertyIds.BODY, body.text)
    val html = body.html
    if (html != null) {
        put(PropertyIds.HTML, binaryValue(html.toByteArray()))
        put(PropertyIds.RTF_IN_SYNC, booleanValue(false))
    }
    put(PropertyIds.INTERNET_CODEPAGE, intValue(CODEPAGE_UTF_8))
    put(PropertyIds.NATIVE_BODY, intValue(if (html != null) NATIVE_BODY_HTML else NATIVE_BODY_TEXT))
}

private fun createSearchKey(message: PstMessage): ByteArray {
    val searchKey = message.searchKey
    if (searchKey.isNotEmpty()) return searchKey

    val digest = MessageDigest.getInstance("SHA-256")
    listOf(message.messageId, message.subject, message.bestTime.toString()).forEach { value ->
        digest.update(value.orEmpty().toByteArray())
    }
    return digest.digest().copyOf(SEARCH_KEY_SIZE)
}
