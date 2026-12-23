package net.thunderbird.feature.mail.outlookimport.internal.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.molecule.input.CheckboxInput
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.outlookimport.ImportedFile
import net.thunderbird.feature.mail.outlookimport.internal.R
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Error
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Event
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Folder
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.State

private const val PATH_SEPARATOR = " / "

@Composable
internal fun OutlookImportContent(
    state: State,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val contentModifier = modifier.fillMaxSize().padding(contentPadding)
    when (state) {
        State.Loading -> LoadingView(modifier = contentModifier)
        is State.Start -> StartContent(state, onEvent, contentModifier)
        is State.Selection -> SelectionContent(state, onEvent, contentModifier)
        is State.Progress -> OutlookImportProgress(state.outlookImport, onEvent, contentModifier)
    }
}

@Composable
private fun StartContent(state: State.Start, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        item { TextBodyMedium(text = stringResource(R.string.outlook_import_description)) }
        item { TextBodyMedium(text = stringResource(R.string.outlook_import_local_only_notice)) }
        if (state.error != null) {
            item { TextBodyMedium(text = state.error.text(), color = BoltTheme.colors.error) }
        }
        item {
            ButtonFilled(
                text = stringResource(R.string.outlook_import_choose_file_action),
                onClick = { onEvent(Event.OnChooseFileClick) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.importedFiles.isNotEmpty()) {
            item { TextTitleMedium(text = stringResource(R.string.outlook_import_imported_files_title)) }
            items(items = state.importedFiles, key = { it.id }) { file ->
                ImportedFileItem(file, onRemoveClick = { onEvent(Event.OnRemoveClick(file)) })
            }
        }
    }

    if (state.fileToRemove != null) {
        AlertDialog(
            title = stringResource(R.string.outlook_import_remove_dialog_title),
            text = stringResource(R.string.outlook_import_remove_dialog_text, state.fileToRemove.name),
            confirmText = stringResource(R.string.outlook_import_remove_action),
            onConfirmClick = { onEvent(Event.OnRemoveConfirmed) },
            onDismissRequest = { onEvent(Event.OnRemoveDismissed) },
            dismissText = stringResource(R.string.outlook_import_cancel_action),
            onDismissClick = { onEvent(Event.OnRemoveDismissed) },
        )
    }
}

@Composable
private fun ImportedFileItem(file: ImportedFile, onRemoveClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.half)) {
        TextBodyLarge(text = file.name)
        TextBodyMedium(
            text = pluralStringResource(R.plurals.outlook_import_messages, file.messageCount, file.messageCount),
        )
        ButtonOutlined(
            text = stringResource(R.string.outlook_import_remove_from_device_action),
            onClick = onRemoveClick,
        )
    }
}

@Composable
private fun SelectionContent(state: State.Selection, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Column(
                    modifier = Modifier.padding(BoltTheme.spacings.double),
                    verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
                ) {
                    TextTitleMedium(text = state.fileName)
                    TextBodyMedium(text = stringResource(R.string.outlook_import_selection_description))
                    if (state.damagedFolderCount > 0) {
                        TextBodyMedium(
                            text = pluralStringResource(
                                R.plurals.outlook_import_damaged_folders,
                                state.damagedFolderCount,
                                state.damagedFolderCount,
                            ),
                            color = BoltTheme.colors.error,
                        )
                    }
                }
            }
            items(items = state.folders, key = { it.id }) { folder ->
                CheckboxInput(
                    text = folder.label(),
                    checked = folder.isSelected,
                    onCheckedChange = { onEvent(Event.OnFolderClick(folder.id)) },
                )
            }
        }
        SelectionSummary(state, onEvent)
    }
}

@Composable
private fun SelectionSummary(state: State.Selection, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
    ) {
        TextTitleMedium(
            text = stringResource(
                R.string.outlook_import_summary,
                pluralStringResource(R.plurals.outlook_import_messages, state.messageCount, state.messageCount),
                formatSize(state.estimatedBytes),
            ),
        )
        TextBodyMedium(text = stringResource(R.string.outlook_import_free_space, formatSize(state.freeBytes)))
        if (state.isSpaceLow) {
            TextBodyMedium(
                text = stringResource(R.string.outlook_import_low_space_warning),
                color = BoltTheme.colors.error,
            )
        }
        ButtonFilled(
            text = stringResource(R.string.outlook_import_start_action),
            onClick = { onEvent(Event.OnStartClick) },
            enabled = state.canStart,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Error.text(): String = stringResource(
    when (this) {
        Error.INVALID_FILE -> R.string.outlook_import_error_invalid_file
        Error.UNSUPPORTED_FILE -> R.string.outlook_import_error_unsupported_file
        Error.FILE_UNAVAILABLE -> R.string.outlook_import_error_file_unavailable
        Error.FILE_NOT_ON_DEVICE -> R.string.outlook_import_error_file_not_on_device
        Error.NO_MESSAGES -> R.string.outlook_import_error_no_messages
    },
)

@Composable
private fun Folder.label(): String = stringResource(
    R.string.outlook_import_folder_label,
    path.joinToString(PATH_SEPARATOR),
    pluralStringResource(R.plurals.outlook_import_messages, messageCount, messageCount),
    formatSize(estimatedBytes),
)

@Composable
private fun formatSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)
