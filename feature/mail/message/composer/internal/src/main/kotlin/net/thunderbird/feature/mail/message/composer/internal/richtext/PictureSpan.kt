package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.text.Annotation
import android.text.style.ReplacementSpan

private const val PLACEHOLDER_ALPHA = 0x40

/**
 * Draws a picture in place of the character it is attached to.
 *
 * @param bitmap `null` while the picture is loading.
 */
internal class PictureSpan(
    val annotation: Annotation,
    val bitmap: Bitmap?,
    val width: Int,
    val height: Int,
    description: String,
) : ReplacementSpan() {
    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) contentDescription = description
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) {
            fm.ascent = -height
            fm.top = fm.ascent
            fm.descent = 0
            fm.bottom = 0
        }
        return width
    }

    @Suppress("LongParameterList")
    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val bounds = RectF(x, (y - height).toFloat(), x + width, y.toFloat())
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val placeholderPaint = Paint().apply {
                color = paint.color
                alpha = PLACEHOLDER_ALPHA
            }
            canvas.drawRect(bounds, placeholderPaint)
        }
    }
}
