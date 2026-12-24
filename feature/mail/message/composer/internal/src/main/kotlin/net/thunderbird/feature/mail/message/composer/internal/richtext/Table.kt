package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spanned

private const val TABLE_CSS = "border-collapse:collapse"
private const val CELL_CSS = "border:1px solid #ccc;padding:2px 6px"

/** Larger tables make the message field slow. */
private const val MAX_CELL_COUNT = 2_000

/**
 * The cells of a table, from left to right and top to bottom. They cover the whole table without overlapping.
 */
internal data class Table(val rowCount: Int, val columnCount: Int, val cells: List<TableCell>) {
    val isTooLarge: Boolean get() = rowCount * columnCount > MAX_CELL_COUNT

    /**
     * @param isCompact Whether to leave out borders and spacing, which are the same for all tables.
     * @param defaultCss The font and size. They are written to each cell, because some apps ignore the ones around a
     *   table.
     */
    fun toHtml(isCompact: Boolean, defaultCss: String = ""): String = buildString {
        append(if (isCompact) "<table>" else """<table style="$TABLE_CSS">""")
        append("<tbody>")
        val cellsByRow = cells.groupBy { it.row }
        for (row in 0 until rowCount) {
            append("<tr>")
            cellsByRow[row]?.forEach { appendCell(it, isCompact, defaultCss) }
            append("</tr>")
        }
        append("</tbody></table>")
    }

    private fun StringBuilder.appendCell(cell: TableCell, isCompact: Boolean, defaultCss: String) {
        val css = listOfNotNull(
            CELL_CSS.takeUnless { isCompact },
            defaultCss.takeUnless { it.isEmpty() },
            cell.alignment?.toCss(),
            cell.textColor?.let { "color:${it.css}" },
            cell.fillColor?.let { "background-color:${it.css}" },
        )
        append("<td")
        if (cell.columnSpan > 1) append(""" colspan="${cell.columnSpan}"""")
        if (cell.rowSpan > 1) append(""" rowspan="${cell.rowSpan}"""")
        if (css.isNotEmpty()) append(css.joinToString(separator = ";", prefix = " style=\"", postfix = "\""))
        append('>')
        append(RichTextHtmlWriter(cell.content).writeCell())
        append("</td>")
    }

    /**
     * Writes one line per row with tabs between the columns.
     */
    fun toPlainText(cellToPlainText: (CharSequence) -> String): String {
        val rows = List(rowCount) { Array(columnCount) { "" } }
        cells.forEach { cell ->
            rows[cell.row][cell.column] = cellToPlainText(cell.content).replace('\n', ' ').replace('\t', ' ')
        }
        return rows.joinToString(separator = "\n") { it.joinToString(separator = "\t").trimEnd() }
    }
}

internal data class TableCell(
    val content: Spanned,
    val row: Int,
    val column: Int,
    val rowSpan: Int = 1,
    val columnSpan: Int = 1,
    val alignment: TextAlignment? = null,
    val textColor: RgbColor? = null,
    val fillColor: RgbColor? = null,
)
