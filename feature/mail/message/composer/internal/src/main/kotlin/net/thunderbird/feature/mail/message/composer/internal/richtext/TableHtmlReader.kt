package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.SpannedString
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.TextNode

private const val MAX_COLUMN_SPAN = 1_000

/** Prevents a few cells that span many rows and columns from using up the memory. */
private const val MAX_GRID_SIZE = 100_000

private val ROW_GROUPS = setOf("thead", "tbody", "tfoot")
private val CELLS = setOf("td", "th")

/**
 * Reads the visible content and the supported formatting of an HTML table. Everything else is dropped, e.g. formulas,
 * comments and hidden cells of spreadsheets.
 *
 * @see RichTextHtmlReader
 */
internal class TableHtmlReader(
    private val styleSheet: StyleSheet,
    private val isPasting: Boolean,
    private val defaultAttributes: Map<TextAttribute, String> = emptyMap(),
) {
    /**
     * @return `null` if there is nothing to display as a table.
     */
    fun read(table: Element): Table? {
        val rows = table.children()
            .flatMap { if (it.normalName() in ROW_GROUPS) it.children() else listOf(it) }
            .filter { it.normalName() == "tr" }
        val cells = placeCells(rows).orEmpty()
        val columnCount = cells.maxOfOrNull { it.column + it.columnSpan } ?: return null

        val hiddenRows = rows.indices.filter { styleSheet.stylesOf(rows[it]).isHidden } +
            cells.findHiddenTracks { it.row }
        val hiddenColumns = findHiddenColumns(table) + cells.findHiddenTracks { it.column }
        val css = styleSheet.stylesOf(table)
        return createTable(
            cells = cells,
            rows = VisibleTracks(rows.size, hiddenRows.toSet()),
            columns = VisibleTracks(columnCount, hiddenColumns),
        )?.copy(
            hasBorders = isPasting || css["border"] != NO_BORDER,
            isFullWidth = !isPasting && css["width"] == FULL_WIDTH,
        )
    }

    /**
     * Finds the rows or columns in which all cells are hidden.
     */
    private fun List<PlacedCell>.findHiddenTracks(track: (PlacedCell) -> Int): Set<Int> {
        return groupBy(track).filterValues { cells -> cells.all { it.isHidden } }.keys
    }

    /**
     * Finds the position of each cell, which depends on the cells that span multiple rows and columns before it.
     */
    private fun placeCells(rows: List<Element>): List<PlacedCell>? {
        val cells = mutableListOf<PlacedCell>()
        // For each column, the first row that isn't covered by a cell above it.
        val firstFreeRows = mutableListOf<Int>()
        rows.forEachIndexed { row, rowElement ->
            var column = 0
            rowElement.children().filter { it.normalName() in CELLS }.forEach { element ->
                while (column < firstFreeRows.size && firstFreeRows[column] > row) column++

                val columnSpan = element.readSpan("colspan", MAX_COLUMN_SPAN)
                val rowSpan = element.readSpan("rowspan", rows.size - row)
                while (firstFreeRows.size < column + columnSpan) firstFreeRows += 0
                if (firstFreeRows.size.toLong() * rows.size > MAX_GRID_SIZE) return null

                for (index in column until column + columnSpan) firstFreeRows[index] = row + rowSpan
                cells += PlacedCell(element, row, column, rowSpan, columnSpan, styleSheet.stylesOf(element).isHidden)
                column += columnSpan
            }
        }
        return cells
    }

    private fun Element.readSpan(attribute: String, max: Int): Int {
        return attr(attribute).trim().toIntOrNull()?.coerceIn(1, max) ?: 1
    }

    private fun findHiddenColumns(table: Element): Set<Int> {
        val columns = table.children()
            .flatMap { if (it.normalName() == "colgroup") it.children() else listOf(it) }
            .filter { it.normalName() == "col" }
        var index = 0
        return buildSet {
            columns.forEach { column ->
                val span = column.readSpan("span", MAX_COLUMN_SPAN)
                if (styleSheet.stylesOf(column).isHidden) addAll(index until index + span)
                index += span
            }
        }
    }

    private fun createTable(cells: List<PlacedCell>, rows: VisibleTracks, columns: VisibleTracks): Table? {
        if (rows.count == 0 || columns.count == 0) return null

        val isCovered = Array(rows.count) { BooleanArray(columns.count) }
        val visibleCells = cells.mapNotNull { cell ->
            val row = rows.position(cell.row)
            val column = columns.position(cell.column)
            val rowSpan = rows.position(cell.row + cell.rowSpan) - row
            val columnSpan = columns.position(cell.column + cell.columnSpan) - column
            val isOverlapping = (row until row + rowSpan).any { y ->
                (column until column + columnSpan).any { isCovered[y][it] }
            }
            val isEmpty = rowSpan == 0 || columnSpan == 0
            if (cell.isHidden || isEmpty || isOverlapping) return@mapNotNull null

            for (y in row until row + rowSpan) isCovered[y].fill(true, column, column + columnSpan)
            readCell(cell.element).copy(row = row, column = column, rowSpan = rowSpan, columnSpan = columnSpan)
        }
        val missingCells = isCovered.flatMapIndexed { row, columnsCovered ->
            columnsCovered.indices.filterNot { columnsCovered[it] }
                .map { TableCell(SpannedString(""), row = row, column = it) }
        }
        return Table(
            rowCount = rows.count,
            columnCount = columns.count,
            cells = (visibleCells + missingCells).sortedWith(compareBy({ it.row }, { it.column })),
        )
    }

    private fun readCell(element: Element): TableCell {
        // The elements up to the table, because cells inherit most properties.
        val elements = generateSequence(element) { if (it.normalName() == "table") null else it.parent() }.toList()
        val css = elements.map { styleSheet.stylesOf(it) }
        val headerStyles = if (element.normalName() == "th") setOf(InlineStyle.BOLD) else emptySet()
        val styles = css.foldRight(headerStyles) { properties, styles -> styles.withCss(properties) }

        val attributes = css.foldRight(emptyMap<TextAttribute, String>()) { properties, attributes ->
            attributes.withCss(properties - "color", isInline = false)
        }

        // Some apps set the text color of a cell there. In other cases it is a part of the text.
        val textElement = if (isPasting) element.findOnlyFormattedElement() else element
        val textColor = RgbColor.parse(styleSheet.stylesOf(textElement)["color"] ?: textElement.attr("color"))
            ?: css.firstNotNullOfOrNull { it["color"] }?.let { RgbColor.parse(it) }
        val fillColor = elements.zip(css).firstNotNullOfOrNull { (parent, properties) ->
            RgbColor.parse(properties["background-color"] ?: properties["background"] ?: parent.attr("bgcolor"))
        }
        val alignment = elements.zip(css).firstNotNullOfOrNull { (parent, properties) ->
            // The attribute of the table is about the position of the table itself.
            val attribute = if (parent.normalName() == "table") "" else parent.attr("align").lowercase()
            // Excel uses the invalid value "general" for cells without an alignment.
            val align = properties["text-align"]?.takeIf { it != "general" } ?: attribute
            TextAlignment.parse(align)
        }
        val cell = TableCell(
            content = RichTextHtmlReader(styleSheet, isPasting, defaultAttributes, isReadingCell = true)
                .read(element, styles, if (isPasting) emptyMap() else attributes),
            row = 0,
            column = 0,
            alignment = alignment,
        )
        return cell.withColors(textColor, fillColor)
    }

    /**
     * Finds the element that contains the whole text of a cell.
     */
    private fun Element.findOnlyFormattedElement(): Element {
        val child = childNodes().singleOrNull { it !is TextNode || it.getWholeText().isNotBlank() } as? Element
        return child?.findOnlyFormattedElement() ?: this
    }

    /**
     * Drops colors that look like the default, because these don't work when the message is displayed using a dark
     * theme. For the same reason, a cell with a fill color always needs a text color.
     */
    private fun TableCell.withColors(textColor: RgbColor?, fillColor: RgbColor?): TableCell {
        val hasDefaultText = textColor == null || textColor == RgbColor.BLACK
        return when {
            hasDefaultText && (fillColor == null || fillColor == RgbColor.WHITE) -> this
            fillColor == null -> copy(textColor = textColor)
            else -> copy(textColor = textColor ?: fillColor.contrastingColor, fillColor = fillColor)
        }
    }

    private class PlacedCell(
        val element: Element,
        val row: Int,
        val column: Int,
        val rowSpan: Int,
        val columnSpan: Int,
        val isHidden: Boolean,
    )

    /**
     * Rows or columns, and their positions without the hidden ones.
     */
    private class VisibleTracks(size: Int, hidden: Set<Int>) {
        private val positions = (0 until size).runningFold(0) { position, index ->
            if (index in hidden) position else position + 1
        }

        val count: Int get() = positions.last()

        fun position(index: Int): Int = positions[index]
    }
}
