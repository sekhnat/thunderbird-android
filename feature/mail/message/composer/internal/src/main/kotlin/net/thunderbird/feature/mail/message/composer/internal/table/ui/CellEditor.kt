package net.thunderbird.feature.mail.message.composer.internal.table.ui

import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.richtext.DefaultRichTextEditor
import net.thunderbird.feature.mail.message.composer.internal.richtext.DefaultRichTextHtmlConverter
import net.thunderbird.feature.mail.message.composer.internal.richtext.RichTextToolbar
import net.thunderbird.feature.mail.message.composer.internal.richtext.RichTextToolbarActions
import net.thunderbird.feature.mail.message.composer.internal.richtext.TextAlignment
import net.thunderbird.feature.mail.message.composer.internal.richtext.cellAt
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Editor
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Event
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle

private const val MAX_LINES = 5

/**
 * Edits the text of the selected cell in a field that is larger than the cell.
 */
@Composable
internal fun CellEditor(
    editor: Editor,
    defaultTextStyle: DefaultTextStyle,
    imeOptions: Int,
    isToolbarVisible: Boolean,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnEvent by rememberUpdatedState(onEvent)
    val editText = remember(context, imeOptions) { createEditText(context, imeOptions) }
    val converter = remember { DefaultRichTextHtmlConverter() }
    val textEditor = remember(editText) {
        lateinit var textEditor: DefaultRichTextEditor
        val notifyContentChanged = {
            if (!textEditor.isUpdatingText) {
                currentOnEvent(
                    Event.OnContentChange(converter.fromHtml(textEditor.cellHtml)),
                )
            }
        }
        textEditor = DefaultRichTextEditor(editText, FrameLayout(context), converter, notifyContentChanged)
        textEditor.defaultTextStyle = defaultTextStyle
        editText.doAfterTextChanged { notifyContentChanged() }
        textEditor
    }
    val toolbarState by textEditor.toolbarState.collectAsState()
    val cell = editor.table.cellAt(editor.selectedCell.row, editor.selectedCell.column)
    val hint = stringResource(R.string.table_editor_cell_hint)

    LaunchedEffect(textEditor, editor.contentRevision) {
        textEditor.setCellContent(cell?.content ?: "")
        editText.setSelection(editText.length())
        editText.requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(editText, 0)
    }

    Column(modifier = modifier) {
        AndroidView(
            factory = { editText },
            update = { it.hint = hint },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BoltTheme.spacings.default),
        )
        if (isToolbarVisible) {
            RichTextToolbar(
                state = toolbarState.copy(alignment = cell?.alignment ?: TextAlignment.LEFT),
                actions = remember(textEditor) {
                    CellToolbarActions(textEditor, onAlignmentClick = { currentOnEvent(Event.OnAlignmentClick(it)) })
                },
            )
        }
    }
}

private fun createEditText(context: Context, imeOptions: Int) = EditText(context).apply {
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
        InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    gravity = Gravity.TOP
    this.imeOptions = imeOptions
    maxLines = MAX_LINES
}

/**
 * The alignment is the one of the cell and not of its lines.
 */
private class CellToolbarActions(
    private val textEditor: RichTextToolbarActions,
    private val onAlignmentClick: (TextAlignment) -> Unit,
) : RichTextToolbarActions by textEditor {
    override fun setAlignment(alignment: TextAlignment) = onAlignmentClick(alignment)
}
