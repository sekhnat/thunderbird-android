package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.Spanned
import android.text.style.LeadingMarginSpan
import android.text.style.UpdateLayout

private const val LIST_MARGIN_EM = 1.75f
private const val QUOTE_MARGIN_EM = 0.75f
private const val MARKER_GAP_EM = 0.5f
private const val QUOTE_BAR_WIDTH_EM = 0.15f
private const val QUOTE_BAR_ALPHA = 0x80
internal const val DEFAULT_TEXT_SIZE_PX = 16f

/**
 * Draws the bullet, number or quote bar of a line. The marker is not part of the text.
 *
 * Implements [UpdateLayout], so the text is laid out again when this is added to or removed from a line.
 */
internal class BlockDecorationSpan(
    val style: BlockStyle,
    val number: Int,
    val textSize: Float,
) : LeadingMarginSpan, UpdateLayout {

    override fun getLeadingMargin(first: Boolean): Int {
        val margin = if (style == BlockStyle.QUOTE) QUOTE_MARGIN_EM else LIST_MARGIN_EM
        return (margin * textSize).toInt()
    }

    @Suppress("LongParameterList")
    override fun drawLeadingMargin(
        canvas: Canvas,
        paint: Paint,
        x: Int,
        dir: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        first: Boolean,
        layout: Layout?,
    ) {
        if (style == BlockStyle.QUOTE) {
            drawQuoteBar(canvas, paint, x, dir, top, bottom)
        } else if ((text as Spanned).getSpanStart(this) == start) {
            val marker = if (style == BlockStyle.BULLETED_LIST) "•" else "$number."
            val markerEnd = x + dir * (getLeadingMargin(true) - MARKER_GAP_EM * textSize)
            val markerX = if (dir > 0) markerEnd - paint.measureText(marker) else markerEnd
            canvas.drawText(marker, markerX, baseline.toFloat(), paint)
        }
    }

    @Suppress("LongParameterList")
    private fun drawQuoteBar(canvas: Canvas, paint: Paint, x: Int, dir: Int, top: Int, bottom: Int) {
        val oldStyle = paint.style
        val oldAlpha = paint.alpha
        val barEnd = x + dir * QUOTE_BAR_WIDTH_EM * textSize
        paint.style = Paint.Style.FILL
        paint.alpha = QUOTE_BAR_ALPHA
        canvas.drawRect(minOf(x.toFloat(), barEnd), top.toFloat(), maxOf(x.toFloat(), barEnd), bottom.toFloat(), paint)
        paint.style = oldStyle
        paint.alpha = oldAlpha
    }
}
