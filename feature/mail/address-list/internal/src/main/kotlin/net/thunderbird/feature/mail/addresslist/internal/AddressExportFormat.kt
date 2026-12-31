package net.thunderbird.feature.mail.addresslist.internal

import net.thunderbird.feature.mail.addresslist.KnownAddress

private const val LINE_END = "\r\n"

/** Without this, Excel doesn't recognize the encoding. */
private const val BYTE_ORDER_MARK = "\uFEFF"
private const val CSV_HEADER = "Name,Email"
private const val FORMULA_START_CHARACTERS = "=+-@"

private val VCARD_SPECIAL_CHARACTERS_REGEX = Regex("[\\\\,;]")
private val LINE_BREAK_REGEX = Regex("\r\n|\r|\n")

/**
 * The type of file the addresses are exported to.
 */
internal enum class AddressExportFormat(val mimeType: String, val fileName: String, val fileExtension: String) {
    /** A table for spreadsheets. */
    CSV(mimeType = "text/csv", fileName = "email-addresses", fileExtension = "csv"),

    /** Contacts that can be imported by other apps. */
    VCARD(mimeType = "text/x-vcard", fileName = "email-addresses", fileExtension = "vcf"),

    /** An archive with one email of each person. */
    EMAILS(mimeType = "application/zip", fileName = "email-of-each-address", fileExtension = "zip"),
}

internal fun List<KnownAddress>.toCsv(): String = buildString {
    append(BYTE_ORDER_MARK).append(CSV_HEADER).append(LINE_END)
    this@toCsv.forEach { address ->
        append(address.name.orEmpty().toCsvValue())
        append(',')
        append(address.address.toCsvValue())
        append(LINE_END)
    }
}

/**
 * Creates a contact for each address, see RFC 2426.
 */
internal fun List<KnownAddress>.toVCard(): String = buildString {
    this@toVCard.forEach { address ->
        val name = (address.name ?: address.address).toVCardValue()
        append("BEGIN:VCARD").append(LINE_END)
        append("VERSION:3.0").append(LINE_END)
        append("N:;").append(name).append(";;;").append(LINE_END)
        append("FN:").append(name).append(LINE_END)
        append("EMAIL;TYPE=INTERNET:").append(address.address.toVCardValue()).append(LINE_END)
        append("END:VCARD").append(LINE_END)
    }
}

/**
 * Names and addresses are chosen by the senders of emails. The apostrophe prevents spreadsheets from running them as
 * formulas.
 */
private fun String.toCsvValue(): String {
    val value = if (firstOrNull()?.let { it in FORMULA_START_CHARACTERS } == true) "'$this" else this
    return "\"" + value.replace("\"", "\"\"") + "\""
}

private fun String.toVCardValue(): String {
    return replace(VCARD_SPECIAL_CHARACTERS_REGEX) { "\\" + it.value }.replace(LINE_BREAK_REGEX) { "\\n" }
}
