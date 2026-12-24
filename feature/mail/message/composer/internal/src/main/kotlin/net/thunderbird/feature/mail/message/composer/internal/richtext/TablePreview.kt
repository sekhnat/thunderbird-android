package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.ceil

internal const val MAX_PREVIEW_ROWS = 10

private const val MAX_CELL_LINES = 3
private const val MIN_SCALE = 0.6f
private const val HORIZONTAL_PADDING_EM = 0.4f
private const val VERTICAL_PADDING_EM = 0.2f
private const val BORDER_ALPHA = 0x60

/** Tables without borders still need to be recognizable. */
private const val HIDDEN_BORDER_ALPHA = 0x20

/**
 * The first rows of a table. Text that doesn't fit is cut off.
 */
internal class TablePreview(
    private val table: Table,
    private val basePaint: TextPaint,
    val maxWidth: Int,
    moreRowsLabel: (Int) -> String,
) {
    val textSize: Float = basePaint.textSize

    private val rowCount = minOf(table.rowCount, MAX_PREVIEW_ROWS)
    private val cells = table.cells.filter { it.row < rowCount }
    private val textPaint = TextPaint(basePaint)
    private val columnEdges: IntArray
    private val rowEdges: IntArray
    private val cellLayouts: List<CellLayout>
    private val footer: StaticLayout?

    init {
        val naturalWidths = measureColumns()
        val scale = (maxWidth.toFloat() / maxOf(1, naturalWidths.sum())).coerceIn(MIN_SCALE, 1f)
        textPaint.textSize = textSize * scale
        val widths = if (table.isFullWidth) {
            List(table.columnCount) { maxWidth / table.columnCount }
        } else {
            fitColumns(naturalWidths.map { ceil(it * scale).toInt() }, maxWidth)
        }
        columnEdges = widths.runningFold(0, Int::plus).toIntArray()
        cellLayouts = cells.map { cell -> layoutCell(cell) }
        rowEdges = measureRows().runningFold(0, Int::plus).toIntArray()

        val hiddenRowCount = table.rowCount - rowCount
        footer = if (hiddenRowCount > 0) {
            createLayout(moreRowsLabel(hiddenRowCount), textPaint, maxWidth, alignment = null)
        } else {
            null
        }
    }

    val width: Int = maxOf(columnEdges.last(), if (footer != null) minOf(footerWidth(), maxWidth) else 0)

    val height: Int = rowEdges.last() + 1 + (footer?.let { it.height + 2 * verticalPadding } ?: 0)

    private val horizontalPadding: Int get() = ceil(textPaint.textSize * HORIZONTAL_PADDING_EM).toInt()
    private val verticalPadding: Int get() = ceil(textPaint.textSize * VERTICAL_PADDING_EM).toInt()

    fun draw(canvas: Canvas, paint: Paint) {
        val defaultColor = paint.color
        val shapePaint = Paint().apply { strokeWidth = 1f }
        cellLayouts.forEach { cellLayout ->
            val cell = cellLayout.cell
            val left = columnEdges[cell.column].toFloat()
            val top = rowEdges[cell.row].toFloat()
            val right = columnEdges[cell.column + cell.columnSpan].toFloat()
            val bottom = rowEdges[minOf(cell.row + cell.rowSpan, rowCount)].toFloat()

            cell.fillColor?.let { fillColor ->
                shapePaint.style = Paint.Style.FILL
                shapePaint.color = fillColor.argb
                canvas.drawRect(left, top, right, bottom, shapePaint)
            }
            shapePaint.style = Paint.Style.STROKE
            shapePaint.color = defaultColor
            shapePaint.alpha = if (table.hasBorders) BORDER_ALPHA else HIDDEN_BORDER_ALPHA
            canvas.drawRect(left, top, right, bottom, shapePaint)

            canvas.save()
            canvas.clipRect(left, top, right, bottom)
            canvas.translate(left + horizontalPadding, top + verticalPadding)
            cellLayout.layout.paint.color = cell.textColor?.argb ?: defaultColor
            cellLayout.layout.draw(canvas)
            canvas.restore()
        }

        if (footer != null) {
            canvas.save()
            canvas.translate(0f, (rowEdges.last() + verticalPadding).toFloat())
            footer.paint.color = defaultColor
            footer.draw(canvas)
            canvas.restore()
        }
    }

    private fun footerWidth() = ceil(footer?.getLineWidth(0) ?: 0f).toInt()

    /**
     * The width each column needs to display its text without wrapping it. Cells that span multiple columns wrap.
     */
    private fun measureColumns(): List<Int> {
        val widths = IntArray(table.columnCount) { 2 * horizontalPadding }
        cells.filter { it.columnSpan == 1 }.forEach { cell ->
            val textWidth = ceil(Layout.getDesiredWidth(cell.content, textPaint)).toInt() + 1
            widths[cell.column] = maxOf(widths[cell.column], textWidth + 2 * horizontalPadding)
        }
        return widths.toList()
    }

    private fun layoutCell(cell: TableCell): CellLayout {
        val width = columnEdges[cell.column + cell.columnSpan] - columnEdges[cell.column] - 2 * horizontalPadding
        return CellLayout(cell, createLayout(cell.content, TextPaint(textPaint), maxOf(1, width), cell.alignment))
    }

    private fun createLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        alignment: TextAlignment?,
    ): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment((alignment ?: TextAlignment.LEFT).layoutAlignment)
            .setMaxLines(MAX_CELL_LINES)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun measureRows(): List<Int> {
        val heights = IntArray(rowCount)
        cellLayouts.sortedBy { it.cell.rowSpan }.forEach { (cell, layout) ->
            val lastRow = minOf(cell.row + cell.rowSpan, rowCount) - 1
            val missingHeight = layout.height + 2 * verticalPadding - (cell.row..lastRow).sumOf { heights[it] }
            if (missingHeight > 0) heights[lastRow] += missingHeight
        }
        return heights.toList()
    }

    private data class CellLayout(val cell: TableCell, val layout: StaticLayout)
}

/**
 * Makes the widest columns smaller until all columns fit.
 */
internal fun fitColumns(widths: List<Int>, maxWidth: Int): List<Int> {
    var remainingWidth = maxWidth
    var remainingColumns = widths.size
    val fittedWidths = widths.toMutableList()
    widths.withIndex().sortedBy { it.value }.forEach { (index, width) ->
        fittedWidths[index] = minOf(width, remainingWidth / remainingColumns)
        remainingWidth -= fittedWidths[index]
        remainingColumns--
    }
    return fittedWidths
}
