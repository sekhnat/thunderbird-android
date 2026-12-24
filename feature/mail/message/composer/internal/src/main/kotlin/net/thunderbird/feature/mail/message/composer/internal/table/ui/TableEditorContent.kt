package net.thunderbird.feature.mail.message.composer.internal.table.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.chip.ChipFilter
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.richtext.ColorPalette
import net.thunderbird.feature.mail.message.composer.internal.richtext.HIGHLIGHT_COLORS
import net.thunderbird.feature.mail.message.composer.internal.richtext.MenuChip
import net.thunderbird.feature.mail.message.composer.internal.richtext.RgbColor
import net.thunderbird.feature.mail.message.composer.internal.richtext.cellAt
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Editor
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Event
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.TableAction
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle

/** On phones in landscape, the keyboard only leaves enough space for the text of the cell. */
private val MIN_HEIGHT_FOR_TABLE = 280.dp

/**
 * @param defaultTextStyle The font and size of the message.
 * @param imeOptions The keyboard options of the message.
 */
@Composable
internal fun TableEditorContent(
    editor: Editor,
    defaultTextStyle: DefaultTextStyle,
    imeOptions: Int,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding(),
        ) {
            val isKeyboardFillingScreen = maxHeight < MIN_HEIGHT_FOR_TABLE
            Column {
                TopAppBarWithBackButton(
                    title = stringResource(R.string.table_editor_title),
                    onBackClick = { onEvent(Event.OnBackClick) },
                    actions = {
                        ButtonText(
                            text = stringResource(R.string.table_editor_done_action),
                            onClick = { onEvent(Event.OnSaveClick) },
                        )
                    },
                )
                if (!isKeyboardFillingScreen) TableView(editor, onEvent, modifier = Modifier.weight(1f))
                if (editor.isTooLarge) Notice(stringResource(R.string.table_editor_too_large_notice))
                CellEditor(
                    editor = editor,
                    defaultTextStyle = defaultTextStyle,
                    imeOptions = imeOptions,
                    isToolbarVisible = !isKeyboardFillingScreen,
                    onEvent = onEvent,
                )
            }
        }
    }

    if (editor.isDiscardQuestionVisible) DiscardDialog(onEvent)
}

@Composable
private fun TableView(editor: Editor, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        TableGrid(
            table = editor.table,
            selectedCell = editor.selectedCell,
            onCellClick = { onEvent(Event.OnCellClick(it)) },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(BoltTheme.spacings.default),
        )
        DividerHorizontal()
        if (editor.availableActions.isEmpty()) {
            Notice(stringResource(R.string.table_editor_merged_cells_notice))
        } else {
            TableControls(editor, onEvent)
        }
    }
}

@Composable
private fun Notice(text: String) {
    TextBodyMedium(text = text, modifier = Modifier.padding(BoltTheme.spacings.double))
}

@Composable
private fun DiscardDialog(onEvent: (Event) -> Unit) {
    AlertDialog(
        title = stringResource(R.string.table_editor_discard_title),
        text = stringResource(R.string.table_editor_discard_message),
        confirmText = stringResource(R.string.table_editor_discard_action),
        onConfirmClick = { onEvent(Event.OnDiscardConfirmed) },
        dismissText = stringResource(R.string.table_editor_keep_editing_action),
        onDismissClick = { onEvent(Event.OnDiscardDismissed) },
        onDismissRequest = { onEvent(Event.OnDiscardDismissed) },
    )
}

@Composable
private fun TableControls(editor: Editor, onEvent: (Event) -> Unit) {
    var isPaletteOpen by rememberSaveable { mutableStateOf(false) }
    val fillColor = editor.table.cellAt(editor.selectedCell.row, editor.selectedCell.column)?.fillColor

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = BoltTheme.spacings.default),
    ) {
        ActionMenu(stringResource(R.string.table_editor_row_menu), isRowMenu = true, editor.availableActions, onEvent)
        ActionMenu(
            stringResource(R.string.table_editor_column_menu),
            isRowMenu = false,
            editor.availableActions,
            onEvent,
        )
        ChipFilter(
            text = stringResource(R.string.table_editor_shading_action),
            selected = isPaletteOpen || fillColor != null,
            onClick = { isPaletteOpen = !isPaletteOpen },
        )
        ChipFilter(
            text = stringResource(R.string.table_editor_borders_action),
            selected = editor.table.hasBorders,
            onClick = { onEvent(Event.OnBordersClick) },
        )
    }
    if (isPaletteOpen) {
        ColorPalette(
            colors = HIGHLIGHT_COLORS,
            selectedColor = fillColor?.css,
            noColorLabel = R.string.table_editor_no_shading,
            onColorClick = { css -> onEvent(Event.OnFillColorClick(css?.let { RgbColor.parse(it) })) },
        )
    }
}

@Composable
private fun ActionMenu(
    text: String,
    isRowMenu: Boolean,
    availableActions: ImmutableList<TableAction>,
    onEvent: (Event) -> Unit,
) {
    val resources = LocalResources.current
    MenuChip(
        text = text,
        isSelected = false,
        options = availableActions.filter { it.isRowAction == isRowMenu }.toImmutableList(),
        onSelect = { onEvent(Event.OnActionClick(it)) },
        optionToString = { resources.getString(it.label) },
    )
}

private val TableAction.label: Int
    get() = when (this) {
        TableAction.INSERT_ROW_ABOVE -> R.string.table_editor_insert_row_above_action
        TableAction.INSERT_ROW_BELOW -> R.string.table_editor_insert_row_below_action
        TableAction.MOVE_ROW_UP -> R.string.table_editor_move_row_up_action
        TableAction.MOVE_ROW_DOWN -> R.string.table_editor_move_row_down_action
        TableAction.DELETE_ROW -> R.string.table_editor_delete_row_action
        TableAction.INSERT_COLUMN_BEFORE -> R.string.table_editor_insert_column_before_action
        TableAction.INSERT_COLUMN_AFTER -> R.string.table_editor_insert_column_after_action
        TableAction.MOVE_COLUMN_LEFT -> R.string.table_editor_move_column_left_action
        TableAction.MOVE_COLUMN_RIGHT -> R.string.table_editor_move_column_right_action
        TableAction.DELETE_COLUMN -> R.string.table_editor_delete_column_action
    }
