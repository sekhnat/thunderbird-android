package net.thunderbird.feature.mail.message.composer.internal.table.ui

import android.text.Spanned
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.message.composer.internal.richtext.RgbColor
import net.thunderbird.feature.mail.message.composer.internal.richtext.Table
import net.thunderbird.feature.mail.message.composer.internal.richtext.TextAlignment

internal interface TableEditorContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Nothing>

    /**
     * @property editor `null` if no table is being edited.
     * @property result The table to put into the text. This is a part of the state so it doesn't get lost while the
     *   screen is recreated.
     */
    data class State(
        val editor: Editor? = null,
        val result: EditedTable? = null,
    )

    /**
     * @property contentRevision Changes when the content of the selected cell has to be displayed again.
     * @property availableActions What can be done with the row and column of the selected cell.
     */
    data class Editor(
        val table: Table,
        val selectedCell: CellPosition = CellPosition(row = 0, column = 0),
        val contentRevision: Int = 0,
        val availableActions: ImmutableList<TableAction> = persistentListOf(),
        val isDiscardQuestionVisible: Boolean = false,
        val isTooLarge: Boolean = false,
    )

    data class CellPosition(val row: Int, val column: Int)

    /**
     * @property index The position of the table in the text, counting only tables.
     */
    data class EditedTable(val index: Int, val html: String)

    enum class TableAction(val isRowAction: Boolean) {
        INSERT_ROW_ABOVE(isRowAction = true),
        INSERT_ROW_BELOW(isRowAction = true),
        MOVE_ROW_UP(isRowAction = true),
        MOVE_ROW_DOWN(isRowAction = true),
        DELETE_ROW(isRowAction = true),
        INSERT_COLUMN_BEFORE(isRowAction = false),
        INSERT_COLUMN_AFTER(isRowAction = false),
        MOVE_COLUMN_LEFT(isRowAction = false),
        MOVE_COLUMN_RIGHT(isRowAction = false),
        DELETE_COLUMN(isRowAction = false),
    }

    sealed interface Event {
        /**
         * @property maxHtmlLength How large the table can get.
         */
        data class OnOpen(val table: EditedTable, val maxHtmlLength: Int) : Event
        data class OnCellClick(val position: CellPosition) : Event
        data class OnContentChange(val content: Spanned) : Event
        data class OnAlignmentClick(val alignment: TextAlignment) : Event

        /**
         * @property color `null` to remove the shading.
         */
        data class OnFillColorClick(val color: RgbColor?) : Event
        data object OnBordersClick : Event
        data class OnActionClick(val action: TableAction) : Event
        data object OnSaveClick : Event
        data object OnBackClick : Event
        data object OnDiscardConfirmed : Event
        data object OnDiscardDismissed : Event
        data object OnResultHandled : Event
    }
}
