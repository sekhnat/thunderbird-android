package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.Spannable
import android.text.Spanned

internal enum class BlockStyle {
    BULLETED_LIST,
    NUMBERED_LIST,
    QUOTE,
}

/**
 * [Annotation] is used because, unlike custom spans, it survives when the system saves and restores the text.
 */
private const val BLOCK_ANNOTATION_KEY = "net.thunderbird.richtext.block"

/**
 * The lines of a text without their line breaks. There is always at least one line.
 */
internal fun CharSequence.lineRanges(): List<TextRange> = buildList {
    var start = 0
    for (index in this@lineRanges.indices) {
        if (this@lineRanges[index] == '\n') {
            add(TextRange(start, index))
            start = index + 1
        }
    }
    add(TextRange(start, this@lineRanges.length))
}

/**
 * The style of a line is the one that applies to its start. That way a new line continues the style of the previous
 * one, and joining two lines keeps the style of the first one.
 */
internal fun Spanned.blockStyleAt(lineStart: Int): BlockStyle? {
    return blockAnnotations(lineStart, lineStart)
        .maxByOrNull { getSpanStart(it) }
        ?.blockStyle
}

internal fun Spanned.hasBlocks(): Boolean = blockAnnotations(0, length).isNotEmpty()

/**
 * Makes sure there is exactly one annotation for each line with a style, and updates the bullets, numbers and quote
 * bars.
 */
internal fun Spannable.normalizeBlocks(textSize: Float = DEFAULT_TEXT_SIZE_PX) {
    if (hasBlocks() || getSpans(0, length, BlockDecorationSpan::class.java).isNotEmpty()) {
        val lines = lineRanges()
        applyBlocks(lines, lines.map { blockStyleAt(it.start) }, textSize)
    }
}

/**
 * Sets the style of all lines that contain a part of [selection].
 */
internal fun Spannable.setBlockStyle(
    selection: TextRange,
    style: BlockStyle?,
    textSize: Float = DEFAULT_TEXT_SIZE_PX,
) {
    val lines = lineRanges()
    applyBlocks(
        lines = lines,
        styles = lines.map { line -> if (line.isTouchedBy(selection)) style else blockStyleAt(line.start) },
        textSize = textSize,
    )
}

/**
 * The style shared by all lines that contain a part of [selection].
 */
internal fun Spanned.commonBlockStyle(selection: TextRange): BlockStyle? {
    if (!hasBlocks()) return null
    return lineRanges().filter { it.isTouchedBy(selection) }.map { blockStyleAt(it.start) }.distinct().singleOrNull()
}

internal fun TextRange.isTouchedBy(selection: TextRange) = start <= selection.end && end >= selection.start

private fun Spanned.blockAnnotations(start: Int, end: Int): List<Annotation> {
    return getSpans(start, end, Annotation::class.java).filter { it.key == BLOCK_ANNOTATION_KEY }
}

private fun Spannable.applyBlocks(lines: List<TextRange>, styles: List<BlockStyle?>, textSize: Float) {
    val annotations = mutableSetOf<Block>()
    val decorations = mutableSetOf<Block>()
    var number = 0
    lines.zip(styles).forEach { (line, style) ->
        number = if (style == BlockStyle.NUMBERED_LIST) number + 1 else 0
        if (style == null) return@forEach

        annotations += Block(line, style)

        // Includes the line break, because an empty span would also affect the previous line.
        val decorationRange = TextRange(line.start, minOf(line.end + 1, length))
        if (!decorationRange.isEmpty) decorations += Block(decorationRange, style, number)
    }

    blockAnnotations(0, length).forEach { span ->
        val style = span.blockStyle
        if (style == null || !annotations.remove(Block(rangeOf(span), style))) removeSpan(span)
    }
    getSpans(0, length, BlockDecorationSpan::class.java).forEach { span ->
        val isCurrent = span.textSize == textSize && decorations.remove(Block(rangeOf(span), span.style, span.number))
        if (!isCurrent) removeSpan(span)
    }

    annotations.forEach { (range, style) ->
        setSpan(Annotation(BLOCK_ANNOTATION_KEY, style.name), range.start, range.end, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
    decorations.forEach { (range, style, number) ->
        setSpan(BlockDecorationSpan(style, number, textSize), range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

private val Annotation.blockStyle: BlockStyle?
    get() = BlockStyle.entries.firstOrNull { it.name == value }

private data class Block(val range: TextRange, val style: BlockStyle, val number: Int = 0)
