package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spannable
import android.text.Spanned

/** The value of an [InlineStyle] that is switched on. */
internal const val ENABLED = "enabled"

/**
 * Formatting of characters. It is either switched on, or has a value.
 */
internal sealed interface CharacterFormat {
    companion object {
        val entries: List<CharacterFormat> = InlineStyle.entries + TextAttribute.entries
    }
}

/**
 * @property value The value of a [TextAttribute]. It has no meaning for an [InlineStyle].
 */
internal data class FormatRange(val range: TextRange, val value: String)

internal fun Spanned.formatRanges(format: CharacterFormat, start: Int, end: Int): List<FormatRange> = when (format) {
    is InlineStyle -> styleSpans(format, start, end).map { FormatRange(rangeOf(it), ENABLED) }
    is TextAttribute -> attributeRanges(format, start, end)
}

/**
 * @param value `null` to remove the formatting.
 */
internal fun Spannable.setFormat(format: CharacterFormat, start: Int, end: Int, value: String?) = when (format) {
    is InlineStyle -> setStyle(format, start, end, isEnabled = value != null)
    is TextAttribute -> setAttribute(format, start, end, value)
}
