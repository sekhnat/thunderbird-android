package net.thunderbird.feature.mail.message.composer.internal.table.ui

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import net.thunderbird.core.ui.contract.mvi.observeWithoutEffect
import net.thunderbird.feature.mail.message.composer.internal.richtext.DefaultRichTextEditor
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.EditedTable
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorContract.Event
import org.koin.compose.viewmodel.koinViewModel

/**
 * Edits the tables in the text of [textEditor] above everything else on the screen.
 */
@Composable
internal fun TableEditorScreen(
    textEditor: DefaultRichTextEditor,
    modifier: Modifier = Modifier,
    viewModel: TableEditorContract.ViewModel = koinViewModel<TableEditorViewModel>(),
) {
    val (state, dispatch) = viewModel.observeWithoutEffect()
    val result = state.value.result

    LaunchedEffect(textEditor, viewModel) {
        textEditor.onEditTable = { index, html, maxHtmlLength ->
            viewModel.event(Event.OnOpen(EditedTable(index, html), maxHtmlLength))
        }
    }
    LaunchedEffect(result) {
        if (result != null) {
            viewModel.event(Event.OnResultHandled)
            textEditor.replaceTable(result.index, result.html)
        }
    }

    state.value.editor?.let { editor ->
        Dialog(
            onDismissRequest = { dispatch(Event.OnBackClick) },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            @Suppress("DEPRECATION") // Needed for the insets of the keyboard before Android 11.
            SideEffect { window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }

            TableEditorContent(
                editor = editor,
                defaultTextStyle = textEditor.defaultTextStyle,
                imeOptions = textEditor.imeOptions,
                onEvent = dispatch,
                modifier = modifier,
            )
        }
    }
}
