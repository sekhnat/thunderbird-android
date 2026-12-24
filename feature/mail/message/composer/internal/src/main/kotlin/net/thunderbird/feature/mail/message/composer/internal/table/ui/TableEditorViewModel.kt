package net.thunderbird.feature.mail.message.composer.internal.table.ui

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.lifecycle.SavedStateHandle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.mail.message.composer.internal.richtext.MAX_CELL_COUNT
import net.thunderbird.feature.mail.message.composer.internal.richtext.Table
import net.thunderbird.feature.mail.message.composer.internal.richtext.TableCell
import net.thunderbird.feature.mail.message.composer.internal.richtext.changeCell
import net.thunderbird.feature.mail.message.composer.internal.richtext.deleteColumn
import net.thunderbird.feature.mail.message.composer.internal.richtext.deleteRow
import net.thunderbird.feature.mail.message.composer.internal.richtext.hasMergedCells
import net.thunderbird.feature.mail.message.composer.internal.richtext.insertColumn
import net.thunderbird.feature.mail.message.composer.internal.richtext.insertRow
import net.thunderbird.feature.mail.message.composer.internal.richtext.readTable
import net.thunderbird.feature.mail.message.composer.internal.richtext.swapColumns
import net.thunderbird.feature.mail.message.composer.internal.richtext.swapRows
import net.thunderbird.feature.mail.message.composer.internal.richtext.withContent
import net.thunderbird.feature.mail.message.composer.internal.richtext.withFillColor
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.CellPosition
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.EditedTable
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Editor
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Event
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.State
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.TableAction

private const val SAVED_STATE = "tableEditor"
private const val KEY_INDEX = "index"
private const val KEY_ORIGINAL_HTML = "originalHtml"
private const val KEY_HTML = "html"
private const val KEY_MAX_HTML_LENGTH = "maxHtmlLength"
private const val KEY_ROW = "row"
private const val KEY_COLUMN = "column"

/**
 * Edits a copy of a table.
 */
internal class TableEditorViewModel(
    private val savedStateHandle: SavedStateHandle,
) : BaseViewModel<State, Event, Nothing>(initialState = State()), TableEditorContract.ViewModel {
    private var original: EditedTable? = null
    private var maxHtmlLength = 0

    init {
        restore()
        savedStateHandle.setSavedStateProvider(SAVED_STATE) {
            val editor = state.value.editor
            bundleOf(
                KEY_INDEX to original?.index,
                KEY_ORIGINAL_HTML to original?.html,
                KEY_HTML to editor?.table?.toHtml(isCompact = true),
                KEY_MAX_HTML_LENGTH to maxHtmlLength,
                KEY_ROW to editor?.selectedCell?.row,
                KEY_COLUMN to editor?.selectedCell?.column,
            )
        }
    }

    private fun restore() {
        val savedState = savedStateHandle.get<Bundle>(SAVED_STATE) ?: return
        val originalHtml = savedState.getString(KEY_ORIGINAL_HTML)
        val table = savedState.getString(KEY_HTML)?.let { readTable(it) }
        if (originalHtml != null && table != null) {
            original = EditedTable(savedState.getInt(KEY_INDEX), originalHtml)
            maxHtmlLength = savedState.getInt(KEY_MAX_HTML_LENGTH)
            openEditor(table, CellPosition(savedState.getInt(KEY_ROW), savedState.getInt(KEY_COLUMN)))
        }
    }

    @Suppress("CyclomaticComplexMethod")
    override fun event(event: Event) {
        when (event) {
            is Event.OnOpen -> open(event)

            is Event.OnCellClick -> changeEditor {
                it.copy(selectedCell = event.position, contentRevision = it.contentRevision + 1)
            }

            is Event.OnContentChange -> changeSelectedCell { it.withContent(event.content) }

            is Event.OnAlignmentClick -> changeSelectedCell { it.copy(alignment = event.alignment) }

            is Event.OnFillColorClick -> changeSelectedCell { it.withFillColor(event.color) }

            Event.OnBordersClick -> changeEditor { it.copy(table = it.table.copy(hasBorders = !it.table.hasBorders)) }

            is Event.OnActionClick -> performAction(event.action)

            Event.OnSaveClick -> save()

            Event.OnBackClick -> if (hasChanges()) {
                changeEditor {
                    it.copy(isDiscardQuestionVisible = true)
                }
            } else {
                close()
            }

            Event.OnDiscardConfirmed -> close()

            Event.OnDiscardDismissed -> changeEditor { it.copy(isDiscardQuestionVisible = false) }

            Event.OnResultHandled -> updateState { it.copy(result = null) }
        }
    }

    private fun open(event: Event.OnOpen) {
        val table = readTable(event.table.html) ?: return
        // Reading a table can change how it is written, which is not a change by the user.
        original = event.table.copy(html = table.toHtml(isCompact = true))
        maxHtmlLength = event.maxHtmlLength
        openEditor(table, CellPosition(row = 0, column = 0))
    }

    private fun openEditor(table: Table, selectedCell: CellPosition) {
        updateState { it.copy(editor = Editor(table, selectedCell).withAvailableActions()) }
    }

    private fun changeEditor(change: (Editor) -> Editor) {
        updateState { state ->
            state.copy(editor = state.editor?.let { change(it.copy(isTooLarge = false)) }?.withAvailableActions())
        }
    }

    private fun changeSelectedCell(change: (TableCell) -> TableCell) = changeEditor { editor ->
        val (row, column) = editor.selectedCell
        editor.copy(table = editor.table.changeCell(row, column, change))
    }

    private fun performAction(action: TableAction) = changeEditor { editor ->
        val table = editor.table
        val (row, column) = editor.selectedCell
        val (newTable, newPosition) = when (action) {
            TableAction.INSERT_ROW_ABOVE -> table.insertRow(row) to CellPosition(row, column)

            TableAction.INSERT_ROW_BELOW -> table.insertRow(row + 1) to CellPosition(row + 1, column)

            TableAction.MOVE_ROW_UP -> table.swapRows(row, row - 1) to CellPosition(row - 1, column)

            TableAction.MOVE_ROW_DOWN -> table.swapRows(row, row + 1) to CellPosition(row + 1, column)

            TableAction.DELETE_ROW -> {
                table.deleteRow(row) to CellPosition(row.coerceAtMost(table.rowCount - 2), column)
            }

            TableAction.INSERT_COLUMN_BEFORE -> table.insertColumn(column) to CellPosition(row, column)

            TableAction.INSERT_COLUMN_AFTER -> table.insertColumn(column + 1) to CellPosition(row, column + 1)

            TableAction.MOVE_COLUMN_LEFT -> table.swapColumns(column, column - 1) to CellPosition(row, column - 1)

            TableAction.MOVE_COLUMN_RIGHT -> table.swapColumns(column, column + 1) to CellPosition(row, column + 1)

            TableAction.DELETE_COLUMN -> {
                table.deleteColumn(column) to CellPosition(row, column.coerceAtMost(table.columnCount - 2))
            }
        }
        editor.copy(table = newTable, selectedCell = newPosition, contentRevision = editor.contentRevision + 1)
    }

    private fun Editor.withAvailableActions(): Editor {
        val (row, column) = selectedCell
        val canInsertRow = (table.rowCount + 1) * table.columnCount <= MAX_CELL_COUNT
        val canInsertColumn = table.rowCount * (table.columnCount + 1) <= MAX_CELL_COUNT
        val actions = TableAction.entries.filter { action ->
            when (action) {
                TableAction.INSERT_ROW_ABOVE, TableAction.INSERT_ROW_BELOW -> canInsertRow
                TableAction.MOVE_ROW_UP -> row > 0
                TableAction.MOVE_ROW_DOWN -> row < table.rowCount - 1
                TableAction.DELETE_ROW -> table.rowCount > 1
                TableAction.INSERT_COLUMN_BEFORE, TableAction.INSERT_COLUMN_AFTER -> canInsertColumn
                TableAction.MOVE_COLUMN_LEFT -> column > 0
                TableAction.MOVE_COLUMN_RIGHT -> column < table.columnCount - 1
                TableAction.DELETE_COLUMN -> table.columnCount > 1
            }
        }
        return copy(availableActions = if (table.hasMergedCells) persistentListOf() else actions.toImmutableList())
    }

    private fun save() {
        val original = original ?: return
        val html = state.value.editor?.table?.toHtml(isCompact = true) ?: return
        if (html.length > maxHtmlLength && html.length > original.html.length) {
            changeEditor { it.copy(isTooLarge = true) }
        } else {
            close()
            updateState { it.copy(result = original.copy(html = html)) }
        }
    }

    private fun hasChanges() = state.value.editor?.table?.toHtml(isCompact = true) != original?.html

    private fun close() {
        original = null
        updateState { it.copy(editor = null) }
    }
}
