package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.Spannable
import android.text.Spanned
import java.util.Locale
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont

/** The size of text without a font size, which is the same in all browsers. */
internal const val NORMAL_FONT_SIZE = 12

/**
 * Formatting of characters with a value.
 *
 * Like for [BlockStyle], an [Annotation] is used because it survives when the system saves and restores the text. It
 * also makes it possible to tell formatting that was copied in this app from the one of other apps.
 */
internal enum class TextAttribute(val key: String) : CharacterFormat {
    /** The name of a [TextFont]. */
    FONT("net.thunderbird.richtext.font"),

    /** The font size in points. */
    SIZE("net.thunderbird.richtext.size"),

    /** The CSS value of a color. */
    COLOR("net.thunderbird.richtext.color"),

    /** The CSS value of a color. */
    HIGHLIGHT("net.thunderbird.richtext.highlight"),
    ;

    fun isValid(value: String): Boolean = when (this) {
        FONT -> fontOf(value) != null
        SIZE -> value.toIntOrNull() in DefaultTextStyle.SIZES.first()..DefaultTextStyle.SIZES.last()
        COLOR, HIGHLIGHT -> RgbColor.parse(value)?.css == value
    }
}

/** Android knows most of the fonts by name. If there is no similar one, it uses the default font. */
internal val TextFont.fontFamily: String get() = displayName.lowercase(Locale.ROOT)

internal fun fontOf(value: String): TextFont? = TextFont.entries.firstOrNull { it.name == value }

internal fun Spanned.attributeAnnotations(
    start: Int = 0,
    end: Int = length,
): List<Pair<TextAttribute, Annotation>> {
    return getSpans(start, end, Annotation::class.java).mapNotNull { annotation ->
        TextAttribute.entries.firstOrNull { it.key == annotation.key && it.isValid(annotation.value) }
            ?.let { it to annotation }
    }
}

internal fun Spanned.attributeRanges(attribute: TextAttribute, start: Int, end: Int): List<FormatRange> {
    return attributeAnnotations(start, end)
        .filter { it.first == attribute }
        .map { (_, annotation) -> FormatRange(rangeOf(annotation), annotation.value) }
}

internal fun Spanned.hasAttributes(): Boolean = attributeAnnotations().any { !rangeOf(it.second).isEmpty }

/**
 * The value shared by all characters between [start] and [end].
 */
internal fun Spanned.commonAttribute(attribute: TextAttribute, start: Int, end: Int): String? {
    if (start >= end) return null

    val ranges = attributeRanges(attribute, start, end)
        .filter { it.range.start < end && it.range.end > start }
        .sortedBy { it.range.start }
    val position = ranges.fold(start) { position, (range, _) ->
        if (range.start <= position) maxOf(position, range.end) else position
    }
    return ranges.map { it.value }.distinct().singleOrNull().takeIf { position >= end }
}

/**
 * @param value `null` to remove the attribute.
 */
internal fun Spannable.setAttribute(attribute: TextAttribute, start: Int, end: Int, value: String?) {
    if (start >= end || (value != null && commonAttribute(attribute, start, end) == value)) return

    var newRange = TextRange(start, end)
    attributeAnnotations(start, end).filter { it.first == attribute }.forEach { (_, annotation) ->
        val range = rangeOf(annotation)
        val isTouching = range.start == end || range.end == start
        when {
            annotation.value == value -> {
                // Continues the range instead of adding another one next to it.
                removeSpan(annotation)
                newRange = TextRange(minOf(newRange.start, range.start), maxOf(newRange.end, range.end))
            }

            !isTouching -> {
                removeSpan(annotation)
                addAttribute(attribute, TextRange(range.start, start), annotation.value)
                addAttribute(attribute, TextRange(end, range.end), annotation.value)
            }
        }
    }
    if (value != null) addAttribute(attribute, newRange, value)
}

private fun Spannable.addAttribute(attribute: TextAttribute, range: TextRange, value: String) {
    if (range.isEmpty) return
    setSpan(Annotation(attribute.key, value), range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

internal fun DefaultTextStyle.toAttributes(): Map<TextAttribute, String> = listOfNotNull(
    font?.let { TextAttribute.FONT to it.name },
    size?.let { TextAttribute.SIZE to it.toString() },
).toMap()
