package net.thunderbird.feature.mail.message.composer.internal.table.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.richtext.Table
import net.thunderbird.feature.mail.message.composer.internal.richtext.TableCell
import net.thunderbird.feature.mail.message.composer.internal.richtext.TextAlignment
import net.thunderbird.feature.mail.message.composer.internal.richtext.toAnnotatedString
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.CellPosition

private val MIN_COLUMN_WIDTH = 96.dp
private val BORDER_WIDTH = 1.dp
private val SELECTION_WIDTH = 3.dp
private const val HIDDEN_BORDER_ALPHA = 0.3f

/**
 * All cells of a table. The columns have the same width, so small ones can be tapped, too.
 */
@Composable
internal fun TableGrid(
    table: Table,
    selectedCell: CellPosition,
    onCellClick: (CellPosition) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val columnWidth = maxOf(maxWidth / table.columnCount, MIN_COLUMN_WIDTH)
        Box(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState()),
        ) {
            TableLayout(table, columnWidth) {
                table.cells.forEach { cell ->
                    Cell(
                        cell = cell,
                        hasBorder = table.hasBorders,
                        isSelected = selectedCell.isIn(cell),
                        onClick = { onCellClick(CellPosition(cell.row, cell.column)) },
                    )
                }
            }
        }
    }
}

private fun CellPosition.isIn(cell: TableCell): Boolean {
    return row in cell.row until cell.row + cell.rowSpan && column in cell.column until cell.column + cell.columnSpan
}

@Composable
private fun TableLayout(table: Table, columnWidth: Dp, content: @Composable () -> Unit) {
    val columnWidthPx = with(LocalDensity.current) { columnWidth.roundToPx() }
    val minRowHeight = with(LocalDensity.current) { BoltTheme.sizes.minTouchTarget.roundToPx() }

    Layout(content = content) { measurables, _ ->
        val rowHeights = IntArray(table.rowCount) { minRowHeight }
        table.cells.zip(measurables).sortedBy { (cell, _) -> cell.rowSpan }.forEach { (cell, measurable) ->
            val rows = cell.row until cell.row + cell.rowSpan
            val missingHeight = measurable.maxIntrinsicHeight(columnWidthPx * cell.columnSpan) -
                rows.sumOf { rowHeights[it] }
            if (missingHeight > 0) rowHeights[rows.last] += missingHeight
        }
        val rowEdges = rowHeights.runningFold(0, Int::plus)
        val placeables = table.cells.zip(measurables).map { (cell, measurable) ->
            val height = rowEdges[cell.row + cell.rowSpan] - rowEdges[cell.row]
            measurable.measure(Constraints.fixed(columnWidthPx * cell.columnSpan, height))
        }
        layout(width = columnWidthPx * table.columnCount, height = rowEdges.last()) {
            table.cells.zip(placeables).forEach { (cell, placeable) ->
                placeable.placeRelative(columnWidthPx * cell.column, rowEdges[cell.row])
            }
        }
    }
}

@Composable
private fun Cell(
    cell: TableCell,
    hasBorder: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(isSelected) {
        if (isSelected) bringIntoViewRequester.bringIntoView()
    }

    val text = remember(cell.content) { cell.content.toAnnotatedString() }
    val description = stringResource(R.string.table_editor_cell_description, cell.row + 1, cell.column + 1, text.text)
    val borderColor = BoltTheme.colors.outline
    Box(
        modifier = Modifier
            .bringIntoViewRequester(bringIntoViewRequester)
            .background(cell.fillColor?.let { Color(it.argb) } ?: Color.Transparent)
            .border(
                width = if (isSelected) SELECTION_WIDTH else BORDER_WIDTH,
                color = when {
                    isSelected -> BoltTheme.colors.primary
                    hasBorder -> borderColor
                    else -> borderColor.copy(alpha = HIDDEN_BORDER_ALPHA)
                },
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            }
            .padding(BoltTheme.spacings.default),
    ) {
        TextBodyMedium(
            text = text,
            color = cell.textColor?.let { Color(it.argb) } ?: Color.Unspecified,
            textAlign = when (cell.alignment) {
                TextAlignment.CENTER -> TextAlign.Center
                TextAlignment.RIGHT -> TextAlign.End
                TextAlignment.LEFT, null -> TextAlign.Start
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
