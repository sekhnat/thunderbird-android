@file:Suppress("MagicNumber")

package net.thunderbird.library.outlook.pst.internal

import java.nio.charset.Charset
import java.nio.charset.IllegalCharsetNameException
import java.nio.charset.UnsupportedCharsetException

/** The numbers from 1250 to 1258 belong to "windows-1250" to "windows-1258". */
private val WINDOWS_CODEPAGES = 1250..1258

/** The numbers from 28591 to 28605 belong to "ISO-8859-1" to "ISO-8859-15". */
private val ISO_8859_CODEPAGES = 28591..28605
private const val ISO_8859_BASE = 28590

private val CODEPAGES = mapOf(
    437 to "IBM437",
    850 to "IBM850",
    852 to "IBM852",
    866 to "IBM866",
    874 to "x-windows-874",
    932 to "windows-31j",
    936 to "GBK",
    949 to "x-windows-949",
    950 to "Big5",
    1200 to "UTF-16LE",
    10000 to "x-MacRoman",
    20127 to "US-ASCII",
    20866 to "KOI8-R",
    20932 to "EUC-JP",
    20936 to "GB2312",
    21866 to "KOI8-U",
    38598 to "ISO-8859-8",
    50220 to "ISO-2022-JP",
    50221 to "ISO-2022-JP",
    50222 to "ISO-2022-JP",
    50225 to "ISO-2022-KR",
    51932 to "EUC-JP",
    51936 to "GB2312",
    51949 to "EUC-KR",
    52936 to "GB2312",
    54936 to "GB18030",
    65000 to "UTF-7",
    65001 to "UTF-8",
)

/** Names used by Java are not always known on Android, and the other way around. */
private val ALTERNATIVE_NAMES = mapOf(
    "x-windows-874" to "TIS-620",
    "windows-31j" to "Shift_JIS",
    "x-windows-949" to "EUC-KR",
    "x-MacRoman" to "macintosh",
)

/** Maps the number used by RTF documents for the charset of a font to a codepage. */
private val FONT_CODEPAGES = mapOf(
    77 to 10000,
    128 to 932,
    129 to 949,
    134 to 936,
    136 to 950,
    161 to 1253,
    162 to 1254,
    163 to 1258,
    177 to 1255,
    178 to 1256,
    186 to 1257,
    204 to 1251,
    222 to 874,
    238 to 1250,
)

/** The lower part of the number of a locale. */
private const val LANGUAGE_MASK = 0x3FF

/** Chinese is written differently, depending on the region. */
private val LOCALE_CODEPAGES = mapOf(0x0404 to 950, 0x0C04 to 950, 0x1404 to 950, 0x0804 to 936, 0x1004 to 936)

/** Languages that are missing use the codepage for Western Europe. */
private val LANGUAGE_CODEPAGES = mapOf(
    0x01 to 1256, // Arabic
    0x02 to 1251, // Bulgarian
    0x05 to 1250, // Czech
    0x08 to 1253, // Greek
    0x0D to 1255, // Hebrew
    0x0E to 1250, // Hungarian
    0x11 to 932, // Japanese
    0x12 to 949, // Korean
    0x15 to 1250, // Polish
    0x18 to 1250, // Romanian
    0x19 to 1251, // Russian
    0x1A to 1250, // Croatian
    0x1B to 1250, // Slovak
    0x1C to 1250, // Albanian
    0x1E to 874, // Thai
    0x1F to 1254, // Turkish
    0x20 to 1256, // Urdu
    0x22 to 1251, // Ukrainian
    0x23 to 1251, // Belarusian
    0x24 to 1250, // Slovenian
    0x25 to 1257, // Estonian
    0x26 to 1257, // Latvian
    0x27 to 1257, // Lithuanian
    0x29 to 1256, // Persian
    0x2A to 1258, // Vietnamese
    0x2F to 1251, // Macedonian
)

/**
 * Returns the codepage Windows uses for a language, or `null` if it is the one for Western Europe.
 */
internal fun codepageForLocale(localeId: Int): Int? {
    return LOCALE_CODEPAGES[localeId] ?: LANGUAGE_CODEPAGES[localeId and LANGUAGE_MASK]
}

/**
 * Returns the charset belonging to the number of a Windows codepage, or `null` if it's unknown.
 */
internal fun charsetForCodepage(codepage: Int): Charset? {
    val name = when (codepage) {
        in WINDOWS_CODEPAGES -> "windows-$codepage"
        in ISO_8859_CODEPAGES -> "ISO-8859-${codepage - ISO_8859_BASE}"
        else -> CODEPAGES[codepage]
    }
    return name?.let { findCharset(it) ?: ALTERNATIVE_NAMES[it]?.let(::findCharset) }
}

/**
 * Returns the codepage used by a font, or `null` if it uses the one of the document.
 */
internal fun codepageForFontCharset(fontCharset: Int): Int? = FONT_CODEPAGES[fontCharset]

private fun findCharset(name: String): Charset? = try {
    Charset.forName(name)
} catch (_: UnsupportedCharsetException) {
    null
} catch (_: IllegalCharsetNameException) {
    null
}
