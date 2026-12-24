package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.text.Annotation
import android.text.SpannableString
import android.text.TextPaint
import android.text.style.ReplacementSpan
import net.thunderbird.feature.mail.message.composer.internal.R

/**
 * Draws a table in place of the character it is attached to.
 */
internal class TableSpan(
    val annotation: Annotation,
    table: Table,
    val defaultSize: Int,
    private val resources: Resources,
    private val availableWidth: () -> Int,
) : ReplacementSpan() {
    private val table = table.withDisplayedAttributes()
    private var preview: TablePreview? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            contentDescription = resources.getString(
                R.string.rich_text_table_description,
                table.rowCount,
                table.columnCount,
            )
        }
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        val preview = getPreview(paint)
        if (fm != null) {
            fm.ascent = -preview.height
            fm.top = fm.ascent
            fm.descent = 0
            fm.bottom = 0
        }
        return preview.width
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
        val preview = getPreview(paint)
        canvas.save()
        canvas.translate(x, (y - preview.height).toFloat())
        preview.draw(canvas, paint)
        canvas.restore()
    }

    private fun Table.withDisplayedAttributes(): Table {
        return copy(
            cells = cells.map { cell ->
                cell.copy(content = SpannableString(cell.content).apply { displayAttributes(defaultSize) })
            },
        )
    }

    private fun getPreview(paint: Paint): TablePreview {
        val maxWidth = availableWidth()
        return preview?.takeIf { it.maxWidth == maxWidth && it.textSize == paint.textSize }
            ?: TablePreview(table, TextPaint(paint), maxWidth) { hiddenRowCount ->
                resources.getQuantityString(R.plurals.rich_text_table_more_rows, hiddenRowCount, hiddenRowCount)
            }.also { preview = it }
    }
}
