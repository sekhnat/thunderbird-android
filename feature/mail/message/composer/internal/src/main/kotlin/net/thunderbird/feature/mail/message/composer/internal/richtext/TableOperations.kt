@file:Suppress("TooManyFunctions")

package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spanned
import android.text.SpannedString

/**
 * Whether some cells span multiple rows or columns. The rows and columns of such a table can't be changed.
 */
internal val Table.hasMergedCells: Boolean get() = cells.any { it.rowSpan > 1 || it.columnSpan > 1 }

internal fun createTable(rowCount: Int, columnCount: Int): Table {
    return buildTable(rowCount, columnCount) { _, _ -> null }.copy(isFullWidth = true)
}

internal fun Table.cellAt(row: Int, column: Int): TableCell? {
    return cells.firstOrNull { cell ->
        row in cell.row until cell.row + cell.rowSpan && column in cell.column until cell.column + cell.columnSpan
    }
}

/**
 * @param row The position of the cell that is replaced by the result of [change].
 */
internal fun Table.changeCell(row: Int, column: Int, change: (TableCell) -> TableCell): Table {
    val changedCell = cellAt(row, column)
    return copy(cells = cells.map { if (it === changedCell) change(it) else it })
}

internal fun TableCell.withContent(content: Spanned): TableCell = copy(content = content)

/**
 * @param fillColor `null` to remove the shading. Like for pasted tables, the text gets a color that can be read on it.
 */
internal fun TableCell.withFillColor(fillColor: RgbColor?): TableCell {
    return copy(fillColor = fillColor, textColor = fillColor?.contrastingColor)
}

/**
 * Adds an empty row that looks like the one next to it.
 *
 * @param index The position of the new row.
 */
internal fun Table.insertRow(index: Int): Table {
    val template = if (index > 0) index - 1 else 0
    return rearrange(rowCount + 1, columnCount) { row, column ->
        when {
            row < index -> cellAt(row, column)
            row == index -> cellAt(template, column)?.withoutContent()
            else -> cellAt(row - 1, column)
        }
    }
}

internal fun Table.insertColumn(index: Int): Table {
    val template = if (index > 0) index - 1 else 0
    return rearrange(rowCount, columnCount + 1) { row, column ->
        when {
            column < index -> cellAt(row, column)
            column == index -> cellAt(row, template)?.withoutContent()
            else -> cellAt(row, column - 1)
        }
    }
}

internal fun Table.deleteRow(index: Int): Table {
    return rearrange(rowCount - 1, columnCount) { row, column -> cellAt(if (row < index) row else row + 1, column) }
}

internal fun Table.deleteColumn(index: Int): Table {
    return rearrange(rowCount, columnCount - 1) { row, column ->
        cellAt(
            row,
            if (column <
                index
            ) {
                column
            } else {
                column + 1
            },
        )
    }
}

internal fun Table.swapRows(first: Int, second: Int): Table {
    return rearrange(rowCount, columnCount) { row, column -> cellAt(swap(row, first, second), column) }
}

internal fun Table.swapColumns(first: Int, second: Int): Table {
    return rearrange(rowCount, columnCount) { row, column -> cellAt(row, swap(column, first, second)) }
}

private fun swap(index: Int, first: Int, second: Int): Int = when (index) {
    first -> second
    second -> first
    else -> index
}

private fun TableCell.withoutContent() = copy(content = SpannedString(""))

private fun Table.rearrange(rowCount: Int, columnCount: Int, getCell: (Int, Int) -> TableCell?): Table {
    check(!hasMergedCells) { "Tables with merged cells can't be rearranged" }
    return copy(
        rowCount = rowCount,
        columnCount = columnCount,
        cells = buildTable(rowCount, columnCount, getCell).cells,
    )
}

private fun buildTable(rowCount: Int, columnCount: Int, getCell: (Int, Int) -> TableCell?): Table {
    require(rowCount > 0 && columnCount > 0) { "A table needs at least one cell" }
    val cells = (0 until rowCount).flatMap { row ->
        (0 until columnCount).map { column ->
            (getCell(row, column) ?: TableCell(SpannedString(""), row, column)).copy(row = row, column = column)
        }
    }
    return Table(rowCount, columnCount, cells)
}
