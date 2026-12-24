package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spanned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em

/**
 * Converts the text to display it with Compose. Lists and quotes get simple markers.
 */
internal fun Spanned.toAnnotatedString(): AnnotatedString = buildAnnotatedString {
    var number = 0
    lineRanges().forEachIndexed { index, line ->
        if (index > 0) append('\n')

        val blockStyle = blockStyleAt(line.start)
        number = if (blockStyle == BlockStyle.NUMBERED_LIST) number + 1 else 0
        when (blockStyle) {
            BlockStyle.BULLETED_LIST -> append("• ")
            BlockStyle.NUMBERED_LIST -> append("$number. ")
            BlockStyle.QUOTE -> append("| ")
            null -> Unit
        }

        val offset = length - line.start
        append(this@toAnnotatedString.subSequence(line.start, line.end).toString())
        CharacterFormat.entries.forEach { format ->
            formatRanges(format, line.start, line.end).forEach { (range, value) ->
                val start = maxOf(range.start, line.start)
                val end = minOf(range.end, line.end)
                if (start < end) addStyle(format.toSpanStyle(value), start + offset, end + offset)
            }
        }
    }
}

private fun CharacterFormat.toSpanStyle(value: String): SpanStyle = when (this) {
    InlineStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)

    InlineStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)

    InlineStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)

    InlineStyle.STRIKETHROUGH -> SpanStyle(textDecoration = TextDecoration.LineThrough)

    TextAttribute.FONT -> SpanStyle(
        fontFamily = fontOf(value)?.let {
            FontFamily(Font(DeviceFontFamilyName(it.fontFamily)))
        },
    )

    TextAttribute.SIZE -> SpanStyle(fontSize = ((value.toFloatOrNull() ?: 1f) / NORMAL_FONT_SIZE).em)

    TextAttribute.COLOR -> SpanStyle(color = value.toColor())

    TextAttribute.HIGHLIGHT -> SpanStyle(background = value.toColor(), color = value.toContrastingColor())
}

private fun String.toColor(): Color = RgbColor.parse(this)?.let { Color(it.argb) } ?: Color.Unspecified

private fun String.toContrastingColor(): Color {
    return RgbColor.parse(this)?.let { Color(it.contrastingColor.argb) } ?: Color.Unspecified
}
