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
 * The type of file the addresses are exported to. The content is always encoded as UTF-8.
 */
internal enum class AddressExportFormat(val mimeType: String, val fileExtension: String) {
    /** A table for spreadsheets. */
    CSV(mimeType = "text/csv", fileExtension = "csv") {
        override fun format(addresses: List<KnownAddress>): String = buildString {
            append(BYTE_ORDER_MARK).append(CSV_HEADER).append(LINE_END)
            addresses.forEach { address ->
                append(address.name.orEmpty().toCsvValue())
                append(',')
                append(address.address.toCsvValue())
                append(LINE_END)
            }
        }
    },

    /** Contacts that can be imported by other apps, see RFC 2426. */
    VCARD(mimeType = "text/x-vcard", fileExtension = "vcf") {
        override fun format(addresses: List<KnownAddress>): String = buildString {
            addresses.forEach { address ->
                val name = (address.name ?: address.address).toVCardValue()
                append("BEGIN:VCARD").append(LINE_END)
                append("VERSION:3.0").append(LINE_END)
                append("N:;").append(name).append(";;;").append(LINE_END)
                append("FN:").append(name).append(LINE_END)
                append("EMAIL;TYPE=INTERNET:").append(address.address.toVCardValue()).append(LINE_END)
                append("END:VCARD").append(LINE_END)
            }
        }
    }, ;

    abstract fun format(addresses: List<KnownAddress>): String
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
