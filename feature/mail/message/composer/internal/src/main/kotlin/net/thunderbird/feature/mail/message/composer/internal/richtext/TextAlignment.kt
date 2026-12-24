package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.Layout
import android.text.Spannable
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.UpdateLayout

private const val ALIGNMENT_ANNOTATION_KEY = "net.thunderbird.richtext.alignment"

/**
 * The alignment of a line or table cell. Lines without one start where the text of the language starts, so there are no
 * lines with [LEFT].
 */
internal enum class TextAlignment(val css: String, val layoutAlignment: Layout.Alignment) {
    LEFT("left", Layout.Alignment.ALIGN_NORMAL),
    CENTER("center", Layout.Alignment.ALIGN_CENTER),
    RIGHT("right", Layout.Alignment.ALIGN_OPPOSITE),
    ;

    companion object {
        fun parse(css: String): TextAlignment? = entries.firstOrNull { it.css == css.trim() }
    }
}

internal fun TextAlignment.toCss(): String = "text-align:$css"

/**
 * Implements [UpdateLayout], so the text is laid out again when this is added to or removed from a line.
 */
internal class LineAlignmentSpan(val textAlignment: TextAlignment) : AlignmentSpan, UpdateLayout {
    override fun getAlignment(): Layout.Alignment = textAlignment.layoutAlignment
}

/**
 * Like for [blockStyleAt], this is the alignment that applies to the start of the line.
 */
internal fun Spanned.alignmentAt(lineStart: Int): TextAlignment? {
    return alignmentAnnotations(lineStart, lineStart).maxByOrNull { getSpanStart(it) }?.alignment
}

internal fun Spanned.hasAlignments(): Boolean = alignmentAnnotations(0, length).isNotEmpty()

/**
 * Sets the alignment of all lines that contain a part of [selection].
 */
internal fun Spannable.setAlignment(selection: TextRange, alignment: TextAlignment?) {
    val lines = lineRanges()
    val newAlignment = alignment.takeIf { it != TextAlignment.LEFT }
    applyAlignments(
        lines = lines,
        alignments = lines.map { if (it.isTouchedBy(selection)) newAlignment else alignmentAt(it.start) },
    )
}

/**
 * Makes sure there is exactly one annotation for each line with an alignment.
 */
internal fun Spannable.normalizeAlignments() {
    if (!hasAlignments() && getSpans(0, length, LineAlignmentSpan::class.java).isEmpty()) return

    val lines = lineRanges()
    applyAlignments(lines, lines.map { alignmentAt(it.start) })
}

/**
 * The alignment shared by all lines that contain a part of [selection].
 */
internal fun Spanned.commonAlignment(selection: TextRange): TextAlignment? {
    if (!hasAlignments()) return TextAlignment.LEFT

    val alignments = lineRanges().filter { it.isTouchedBy(selection) }.map { alignmentAt(it.start) }.distinct()
    return if (alignments.size == 1) alignments.single() ?: TextAlignment.LEFT else null
}

private fun Spanned.alignmentAnnotations(start: Int, end: Int): List<Annotation> {
    return getSpans(start, end, Annotation::class.java).filter { it.key == ALIGNMENT_ANNOTATION_KEY }
}

private fun Spannable.applyAlignments(lines: List<TextRange>, alignments: List<TextAlignment?>) {
    val annotations = mutableSetOf<AlignedRange>()
    val displaySpans = mutableSetOf<AlignedRange>()
    lines.zip(alignments).forEach { (line, alignment) ->
        if (alignment != null) {
            annotations += AlignedRange(line, alignment)
            // Paragraph spans have to include the line break.
            val displayRange = TextRange(line.start, minOf(line.end + 1, length))
            if (!displayRange.isEmpty) displaySpans += AlignedRange(displayRange, alignment)
        }
    }

    alignmentAnnotations(0, length).forEach { span ->
        val alignment = span.alignment
        if (alignment == null || !annotations.remove(AlignedRange(rangeOf(span), alignment))) removeSpan(span)
    }
    getSpans(0, length, LineAlignmentSpan::class.java).forEach { span ->
        if (!displaySpans.remove(AlignedRange(rangeOf(span), span.textAlignment))) removeSpan(span)
    }

    annotations.forEach { (range, alignment) ->
        val annotation = Annotation(ALIGNMENT_ANNOTATION_KEY, alignment.css)
        setSpan(annotation, range.start, range.end, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
    displaySpans.forEach { (range, alignment) ->
        setSpan(LineAlignmentSpan(alignment), range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

private val Annotation.alignment: TextAlignment?
    get() = TextAlignment.parse(value)?.takeIf { it != TextAlignment.LEFT }

private data class AlignedRange(val range: TextRange, val alignment: TextAlignment)
