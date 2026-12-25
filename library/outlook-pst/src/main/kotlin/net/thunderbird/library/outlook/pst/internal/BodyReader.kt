package net.thunderbird.library.outlook.pst.internal

import java.nio.charset.Charset
import net.thunderbird.library.outlook.pst.PstBody

private const val PROPERTY_TEXT = 0x1000
private const val PROPERTY_RTF = 0x1009
private const val PROPERTY_HTML = 0x1013
private const val PROPERTY_INTERNET_CODEPAGE = 0x3FDE

/**
 * Outlook stores the text as it was received, or converted to RTF.
 */
internal class BodyReader(private val properties: ObjectProperties, private val charset: Charset) {
    fun read(): PstBody {
        val text = properties.getString(PROPERTY_TEXT, charset)?.ifBlank { null }
        val html = readHtml()?.ifBlank { null }
        val rtf = if (html == null) readRtf()?.takeIf { it.text.isNotBlank() } else null
        return PstBody(
            text = text ?: rtf?.takeIf { !it.isHtml }?.text,
            html = html ?: rtf?.takeIf { it.isHtml }?.text,
        )
    }

    private fun readHtml(): String? {
        val htmlCharset = properties.getInt(PROPERTY_INTERNET_CODEPAGE)?.let(::charsetForCodepage) ?: charset
        return properties.getBinary(PROPERTY_HTML)?.toString(htmlCharset)?.trimEnd('\u0000')
            ?: properties.getString(PROPERTY_HTML, htmlCharset)
    }

    private fun readRtf(): RtfContent? {
        return properties.getBinary(PROPERTY_RTF)?.let { RtfConverter.convert(CompressedRtf.decompress(it)) }
    }
}
