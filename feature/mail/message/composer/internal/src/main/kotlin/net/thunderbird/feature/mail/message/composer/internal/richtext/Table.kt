package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spanned

private const val TABLE_CSS = "border-collapse:collapse"
internal const val FULL_WIDTH = "100%"
internal const val NO_BORDER = "none"
private const val BORDER_CSS = "border:1px solid #ccc"
private const val PADDING_CSS = "padding:2px 6px"
private const val PERCENT = 100

/** Larger tables make the message field slow. */
internal const val MAX_CELL_COUNT = 2_000

/**
 * The cells of a table, from left to right and top to bottom. They cover the whole table without overlapping.
 *
 * @property isFullWidth Whether the table is as wide as the message and all columns have the same width. Otherwise the
 *   width depends on the content.
 */
internal data class Table(
    val rowCount: Int,
    val columnCount: Int,
    val cells: List<TableCell>,
    val hasBorders: Boolean = true,
    val isFullWidth: Boolean = false,
) {
    val isTooLarge: Boolean get() = rowCount * columnCount > MAX_CELL_COUNT

    /**
     * @param isCompact Whether to leave out borders and spacing, which are the same for all tables.
     * @param defaultCss The font and size. They are written to each cell, because some apps ignore the ones around a
     *   table.
     */
    fun toHtml(isCompact: Boolean, defaultCss: String = ""): String = buildString {
        val css = listOfNotNull(
            TABLE_CSS.takeUnless { isCompact },
            "width:$FULL_WIDTH".takeIf { isFullWidth },
            "border:$NO_BORDER".takeUnless { hasBorders },
        )
        append("<table")
        if (isFullWidth && !isCompact) append(""" width="$FULL_WIDTH"""")
        if (css.isNotEmpty()) append(css.joinToString(separator = ";", prefix = " style=\"", postfix = "\""))
        append(">")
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
            BORDER_CSS.takeIf { hasBorders && !isCompact },
            PADDING_CSS.takeUnless { isCompact },
            defaultCss.takeUnless { it.isEmpty() },
            cell.alignment?.toCss(),
            cell.textColor?.let { "color:${it.css}" },
            cell.fillColor?.let { "background-color:${it.css}" },
        )
        append("<td")
        if (cell.columnSpan > 1) append(""" colspan="${cell.columnSpan}"""")
        if (cell.rowSpan > 1) append(""" rowspan="${cell.rowSpan}"""")
        if (isFullWidth && !isCompact) append(""" width="${PERCENT * cell.columnSpan / columnCount}%"""")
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
