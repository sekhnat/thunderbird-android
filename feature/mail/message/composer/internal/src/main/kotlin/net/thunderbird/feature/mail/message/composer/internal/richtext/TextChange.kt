package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Typeface
import android.text.Annotation
import android.text.Editable
import android.text.Spannable
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.QuoteSpan
import android.text.style.RelativeSizeSpan
import android.text.style.ReplacementSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TextAppearanceSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan

/**
 * A part of the text that is being replaced, and the formatting it had before.
 *
 * Keyboards usually replace the whole word for each typed character. The formatting has to be applied again afterwards,
 * because spans don't reliably survive that.
 */
internal class TextChange(
    private val text: CharSequence,
    private val start: Int,
    count: Int,
    private val newCount: Int,
) {
    val removedTables: List<Annotation> = (text as? Spanned)?.tableAnnotations(start, start + count).orEmpty()

    /**
     * Whether [newText] is the same object, which means that it was edited and not set as a whole.
     */
    fun isEditOf(newText: Editable): Boolean = text === newText

    val newRange: TextRange get() = TextRange(start, start + newCount)

    private val oldText = text.subSequence(start, start + count).toString()
    private val oldStyles = InlineStyle.entries.associateWith { style ->
        (text as? Spanned)?.styleSpans(style, start, start + count).orEmpty().map { (text as Spanned).rangeOf(it) }
    }
    private val oldLinks = (text as? Spanned)?.links(start, start + count).orEmpty()

    /**
     * Restores the formatting of the text that didn't change, and formats the new text like the text it follows or
     * replaces.
     *
     * @param typingStyles Styles the user switched on or off for the text to be typed.
     * @return The range of the inserted text.
     */
    fun applyFormatting(
        text: Editable,
        typingStyles: Map<InlineStyle, Boolean>,
        isFormattingEnabled: Boolean,
    ): TextRange {
        val newText = text.subSequence(start, start + newCount).toString()
        val prefixLength = newText.commonPrefixWith(oldText).length
        val suffixLength = newText.commonSuffixWith(oldText).length
            .coerceAtMost(minOf(newText.length, oldText.length) - prefixLength)
        val inserted = TextRange(start + prefixLength, start + newCount - suffixLength)
        val isReplacement = oldText.length > prefixLength + suffixLength

        text.cleanUpInsertedSpans(inserted, isFormattingEnabled)
        val isStyledText = text.containsFormatting(inserted)

        InlineStyle.entries.forEach { style ->
            val ranges = oldStyles.getValue(style)
            val insertedStyle = when {
                style in typingStyles -> typingStyles.getValue(style)
                isReplacement -> ranges.any { inserted.start in it }
                prefixLength > 0 -> ranges.any { inserted.start - 1 in it }
                else -> start > 0 && text.hasStyle(style, start - 1, start)
            }
            retainedRanges(inserted).forEach { retained ->
                text.restoreStyle(style, retained, ranges)
            }
            if (!isStyledText) text.setStyle(style, inserted.start, inserted.end, insertedStyle)
        }

        restoreLinks(text, inserted, isReplacement, isStyledText)
        return inserted
    }

    private fun restoreLinks(text: Editable, inserted: TextRange, isReplacement: Boolean, isStyledText: Boolean) {
        retainedRanges(inserted).forEach { retained ->
            oldLinks.forEach { link ->
                val range = retained.translate(link.range)
                if (!range.isEmpty && text.links(range.start, range.end).none { it.covers(range) }) {
                    text.setLink(range.start, range.end, link.url)
                }
            }
        }

        // Text typed at the end of a link is not part of it.
        if (isReplacement && !isStyledText) {
            val url = oldLinks.firstOrNull { inserted.start in it.range }?.url
            text.setLink(inserted.start, inserted.end, url)
        }
    }

    private fun LinkRange.covers(other: TextRange) = range.start <= other.start && range.end >= other.end

    /**
     * The unchanged text before and after the inserted text. Positions are absolute.
     */
    private fun retainedRanges(inserted: TextRange): List<RetainedRange> {
        val oldEnd = start + oldText.length
        val newEnd = start + newCount
        val suffixLength = newEnd - inserted.end
        return listOf(
            RetainedRange(old = TextRange(start, inserted.start), new = TextRange(start, inserted.start)),
            RetainedRange(old = TextRange(oldEnd - suffixLength, oldEnd), new = TextRange(inserted.end, newEnd)),
        )
    }

    private fun Spannable.restoreStyle(style: InlineStyle, retained: RetainedRange, oldRanges: List<TextRange>) {
        val styledRanges = oldRanges.map { retained.translate(it) }.filterNot { it.isEmpty }

        var position = retained.new.start
        styledRanges.sortedBy { it.start }.forEach { range ->
            setStyle(style, position, range.start, isEnabled = false)
            setStyle(style, range.start, range.end, isEnabled = true)
            position = maxOf(position, range.end)
        }
        setStyle(style, position, retained.new.end, isEnabled = false)
    }

    private data class RetainedRange(val old: TextRange, val new: TextRange) {
        /**
         * Returns the part of [oldRange] that was retained, at its new position.
         */
        fun translate(oldRange: TextRange): TextRange {
            val offset = new.start - old.start
            return TextRange(maxOf(oldRange.start, old.start) + offset, minOf(oldRange.end, old.end) + offset)
        }
    }
}

private fun Spanned.containsFormatting(range: TextRange): Boolean {
    if (range.isEmpty) return false

    val spans = InlineStyle.entries.flatMap { styleSpans(it, range.start, range.end) } +
        getSpans(range.start, range.end, URLSpan::class.java)
    return spans.any { isInside(it, range) }
}

private fun Spanned.isInside(span: Any, range: TextRange): Boolean {
    return getSpanStart(span) >= range.start && getSpanEnd(span) <= range.end
}

/**
 * Converts the formatting of pasted text to what the editor supports, and removes everything else.
 */
private fun Spannable.cleanUpInsertedSpans(range: TextRange, isFormattingEnabled: Boolean) {
    if (range.isEmpty) return

    getSpans(range.start, range.end, Any::class.java)
        .filter { isInside(it, range) && !isComposingSpan(it) }
        .forEach { span -> if (isFormattingEnabled) convertPastedSpan(span) else removeFormattingSpan(span) }
}

private fun Spannable.convertPastedSpan(span: Any) {
    val range = rangeOf(span)
    when {
        span is BlockDecorationSpan -> Unit

        span is BulletSpan || span is QuoteSpan -> {
            removeSpan(span)
            convertToBlockStyle(span, range)
        }

        span is StyleSpan && span.style == Typeface.BOLD_ITALIC -> {
            removeSpan(span)
            setStyle(InlineStyle.BOLD, range.start, range.end, isEnabled = true)
            setStyle(InlineStyle.ITALIC, range.start, range.end, isEnabled = true)
        }

        span is URLSpan && !LinkUrl.isSafe(span.url.orEmpty()) -> removeSpan(span)

        isUnsupportedSpan(span) -> removeSpan(span)
    }
}

private fun Spannable.removeFormattingSpan(span: Any) {
    val isFormatting = (span is Annotation && !isTableAnnotation(span)) || span is StyleSpan || span is URLSpan ||
        InlineStyle.entries.any { it.matches(span) }
    if (isFormatting || isUnsupportedSpan(span)) removeSpan(span)
}

private fun Spannable.convertToBlockStyle(span: Any, range: TextRange) {
    val style = if (span is BulletSpan) BlockStyle.BULLETED_LIST else BlockStyle.QUOTE
    // The range usually includes the line break, but the next line is not part of the block.
    val end = if (range.end > range.start && this[range.end - 1] == '\n') range.end - 1 else range.end
    setBlockStyle(TextRange(range.start, end), style)
}

private fun isUnsupportedSpan(span: Any): Boolean = when (span) {
    is AbsoluteSizeSpan,
    is AlignmentSpan,
    is BackgroundColorSpan,
    is ForegroundColorSpan,
    is LeadingMarginSpan,
    is RelativeSizeSpan,
    is ReplacementSpan,
    is SubscriptSpan,
    is SuperscriptSpan,
    is TextAppearanceSpan,
    is TypefaceSpan,
    -> true

    else -> false
}
