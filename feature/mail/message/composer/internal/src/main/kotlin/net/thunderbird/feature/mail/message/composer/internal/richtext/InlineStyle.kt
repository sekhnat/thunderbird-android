package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Typeface
import android.text.Spannable
import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan

internal enum class InlineStyle(val htmlTag: String) : CharacterFormat {
    BOLD("b"),
    ITALIC("i"),
    UNDERLINE("u"),
    STRIKETHROUGH("s"),
    ;

    fun createSpan(): CharacterStyle = when (this) {
        BOLD -> StyleSpan(Typeface.BOLD)
        ITALIC -> StyleSpan(Typeface.ITALIC)
        UNDERLINE -> UnderlineSpan()
        STRIKETHROUGH -> StrikethroughSpan()
    }

    fun matches(span: Any): Boolean = when (this) {
        BOLD -> span is StyleSpan && span.style == Typeface.BOLD
        ITALIC -> span is StyleSpan && span.style == Typeface.ITALIC
        UNDERLINE -> span is UnderlineSpan
        STRIKETHROUGH -> span is StrikethroughSpan
    }
}

internal data class TextRange(val start: Int, val end: Int) {
    val isEmpty: Boolean get() = start >= end

    operator fun contains(index: Int): Boolean = index in start until end
}

internal data class LinkRange(val range: TextRange, val url: String)

/**
 * Keyboards mark the word that is being typed using spans like [UnderlineSpan]. These are not part of the formatting.
 */
internal fun Spanned.isComposingSpan(span: Any): Boolean = getSpanFlags(span) and Spanned.SPAN_COMPOSING != 0

internal fun Spanned.rangeOf(span: Any) = TextRange(getSpanStart(span), getSpanEnd(span))

internal fun Spanned.styleSpans(style: InlineStyle, start: Int, end: Int): List<CharacterStyle> {
    return getSpans(start, end, CharacterStyle::class.java).filter { style.matches(it) && !isComposingSpan(it) }
}

/**
 * Whether [style] is applied to all characters between [start] and [end].
 */
internal fun Spanned.hasStyle(style: InlineStyle, start: Int, end: Int): Boolean {
    if (start >= end) return false

    var position = start
    styleSpans(style, start, end)
        .map { rangeOf(it) }
        .sortedBy { it.start }
        .forEach { range ->
            if (range.start <= position) position = maxOf(position, range.end)
        }
    return position >= end
}

internal fun Spannable.setStyle(style: InlineStyle, start: Int, end: Int, isEnabled: Boolean) {
    if (start >= end || (isEnabled && hasStyle(style, start, end))) return

    val spans = styleSpans(style, start, end)
    val ranges = spans.map { rangeOf(it) }
    if (isEnabled) {
        // Includes spans that only touch the range, so there is a single span afterwards.
        spans.forEach { removeSpan(it) }
        val newStart = minOf(start, ranges.minOfOrNull { it.start } ?: start)
        val newEnd = maxOf(end, ranges.maxOfOrNull { it.end } ?: end)
        setSpan(style.createSpan(), newStart, newEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    } else {
        spans.zip(ranges).filter { (_, range) -> range.end > start && range.start < end }.forEach { (span, range) ->
            removeSpan(span)
            setStyle(style, range.start, start, isEnabled = true)
            setStyle(style, end, range.end, isEnabled = true)
        }
    }
}

internal fun Spanned.links(start: Int, end: Int): List<LinkRange> {
    return getSpans(start, end, URLSpan::class.java).map { LinkRange(rangeOf(it), it.url.orEmpty()) }
}

internal fun Spannable.setLink(start: Int, end: Int, url: String?) {
    if (start >= end) return

    getSpans(start, end, URLSpan::class.java).forEach { span ->
        val range = rangeOf(span)
        if (range.end > start && range.start < end) {
            removeSpan(span)
            addLink(TextRange(range.start, start), span.url)
            addLink(TextRange(end, range.end), span.url)
        }
    }

    if (url != null) addLink(TextRange(start, end), url)
}

private fun Spannable.addLink(range: TextRange, url: String) {
    if (!range.isEmpty) setSpan(URLSpan(url), range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}
