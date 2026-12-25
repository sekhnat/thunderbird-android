package net.thunderbird.library.outlook.pst.internal.writer

import net.thunderbird.library.outlook.pst.PstAddress
import net.thunderbird.library.outlook.pst.PstRecipient

private const val ADDRESS_TYPE_SMTP = "SMTP"

/** The type of recipients that are people. */
private const val OBJECT_TYPE_MAIL_USER = 6

private const val RECIPIENT_TO = 1
private const val RECIPIENT_CC = 2
private const val RECIPIENT_BCC = 3

/** Identifies addresses that don't belong to an address book. */
@Suppress("MagicNumber")
private val ONE_OFF_PROVIDER = intArrayOf(
    0x81, 0x2B, 0x1F, 0xA4, 0xBE, 0xA3, 0x10, 0x19, 0x9D, 0x6E, 0x00, 0xDD, 0x01, 0x0F, 0x54, 0x02,
)

/** The strings use UTF-16, and the recipient gets no formatted text in a format only Outlook understands. */
private const val ONE_OFF_FLAGS = 0x9001

private val PstAddress.displayName: String get() = name ?: emailAddress.orEmpty()

internal fun List<PstRecipient>.getDisplayNames(type: PstRecipient.Type): String {
    return filter { it.type == type }.joinToString("; ") { it.address.displayName }
}

/**
 * See [MS-OXCDATA] section 2.2.5.1.
 */
private fun PstAddress.createEntryId(): ByteArray = buildBytes {
    int(0)
    ONE_OFF_PROVIDER.forEach(::byte)
    short(0)
    short(ONE_OFF_FLAGS)
    listOf(displayName, ADDRESS_TYPE_SMTP, emailAddress.orEmpty()).forEach { value ->
        bytes(value.toByteArray(Charsets.UTF_16LE))
        short(0)
    }
}

private fun PstAddress.createSearchKey(): ByteArray {
    return "$ADDRESS_TYPE_SMTP:${emailAddress.orEmpty()}".uppercase().toByteArray() + 0
}

/**
 * The author of a message.
 */
internal fun PstAddress.toRepresentingProperties(): Map<Int, PropertyValue> = buildMap {
    put(PropertyIds.REPRESENTING_NAME, stringValue(displayName))
    put(PropertyIds.REPRESENTING_ADDRESS_TYPE, stringValue(ADDRESS_TYPE_SMTP))
    put(PropertyIds.REPRESENTING_ADDRESS, stringValue(emailAddress.orEmpty()))
    put(PropertyIds.REPRESENTING_SMTP_ADDRESS, stringValue(emailAddress.orEmpty()))
    put(PropertyIds.REPRESENTING_ENTRY_ID, binaryValue(createEntryId()))
    put(PropertyIds.REPRESENTING_SEARCH_KEY, binaryValue(createSearchKey()))
}

/**
 * The mailbox that sent a message.
 */
internal fun PstAddress.toSenderProperties(): Map<Int, PropertyValue> = buildMap {
    put(PropertyIds.SENDER_NAME, stringValue(displayName))
    put(PropertyIds.SENDER_ADDRESS_TYPE, stringValue(ADDRESS_TYPE_SMTP))
    put(PropertyIds.SENDER_ADDRESS, stringValue(emailAddress.orEmpty()))
    put(PropertyIds.SENDER_SMTP_ADDRESS, stringValue(emailAddress.orEmpty()))
    put(PropertyIds.SENDER_ENTRY_ID, binaryValue(createEntryId()))
    put(PropertyIds.SENDER_SEARCH_KEY, binaryValue(createSearchKey()))
}

internal fun PstRecipient.toProperties(): Map<Int, PropertyValue> = buildMap {
    val recipientType = when (type) {
        PstRecipient.Type.TO -> RECIPIENT_TO
        PstRecipient.Type.CC -> RECIPIENT_CC
        PstRecipient.Type.BCC -> RECIPIENT_BCC
    }
    val name = stringValue(address.displayName)
    put(PropertyIds.RECIPIENT_TYPE, intValue(recipientType))
    put(PropertyIds.RESPONSIBILITY, booleanValue(true))
    put(PropertyIds.OBJECT_TYPE, intValue(OBJECT_TYPE_MAIL_USER))
    put(PropertyIds.ENTRY_ID, binaryValue(address.createEntryId()))
    put(PropertyIds.DISPLAY_NAME, name)
    put(PropertyIds.ADDRESS_TYPE, stringValue(ADDRESS_TYPE_SMTP))
    put(PropertyIds.EMAIL_ADDRESS, stringValue(address.emailAddress.orEmpty()))
    put(PropertyIds.SEARCH_KEY, binaryValue(address.createSearchKey()))
    put(PropertyIds.DISPLAY_TYPE, intValue(0))
    put(PropertyIds.SMTP_ADDRESS, stringValue(address.emailAddress.orEmpty()))
    put(PropertyIds.SEVEN_BIT_DISPLAY_NAME, name)
    put(PropertyIds.TRANSMITTABLE_NAME, name)
    put(PropertyIds.SEND_RICH_INFO, booleanValue(false))
}
