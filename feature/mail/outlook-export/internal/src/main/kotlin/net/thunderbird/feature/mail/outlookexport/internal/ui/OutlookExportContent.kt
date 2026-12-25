package net.thunderbird.feature.mail.outlookexport.internal.ui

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
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.molecule.input.CheckboxInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportableFolder
import net.thunderbird.feature.mail.outlookexport.internal.R
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Event
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.State

@Composable
internal fun OutlookExportContent(
    state: State,
    onEvent: (Event) -> Unit,
    onDownloadAllClick: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val contentModifier = modifier.fillMaxSize().padding(contentPadding)
    when (state) {
        State.Loading -> LoadingView(modifier = contentModifier)

        is State.Selection -> Column(modifier = contentModifier) {
            FolderList(state, onEvent, onDownloadAllClick, modifier = Modifier.weight(1f))
            SelectionSummary(state, onEvent)
        }

        is State.Progress -> OutlookExportProgress(state.outlookExport, onEvent, contentModifier)
    }
}

@Composable
private fun FolderList(
    state: State.Selection,
    onEvent: (Event) -> Unit,
    onDownloadAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier) {
        item {
            Column(modifier = Modifier.padding(horizontal = BoltTheme.spacings.double)) {
                TextBodyMedium(
                    text = stringResource(R.string.outlook_export_description),
                    modifier = Modifier.padding(vertical = BoltTheme.spacings.default),
                )
                TextBodyMedium(text = stringResource(R.string.outlook_export_only_on_device_notice))
                ButtonText(
                    text = stringResource(R.string.outlook_export_download_all_action),
                    onClick = onDownloadAllClick,
                )
            }
        }
        items(items = state.folders, key = { it.folder.id.toString() }) { folder ->
            CheckboxInput(
                text = folder.folder.label(),
                checked = folder.isSelected,
                onCheckedChange = { onEvent(Event.OnFolderClick(folder.folder.id)) },
            )
        }
    }
}

@Composable
private fun SelectionSummary(state: State.Selection, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (state.incompleteCount > 0) {
            CheckboxInput(
                text = pluralStringResource(
                    R.plurals.outlook_export_complete_messages_label,
                    state.incompleteCount,
                    state.incompleteCount,
                ),
                checked = state.isCompletingMessages,
                onCheckedChange = { onEvent(Event.OnCompleteMessagesChange(it)) },
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(BoltTheme.spacings.double),
            verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        ) {
            TextTitleMedium(
                text = stringResource(
                    R.string.outlook_export_summary,
                    pluralStringResource(R.plurals.outlook_export_messages, state.messageCount, state.messageCount),
                    formatSize(state.estimatedBytes),
                ),
            )
            if (state.incompleteCount > 0 && state.isCompletingMessages) {
                TextBodyMedium(text = stringResource(R.string.outlook_export_mobile_data_notice))
            }
            if (state.isTooLargeForOutlook) {
                TextBodyMedium(
                    text = stringResource(R.string.outlook_export_too_large_warning),
                    color = BoltTheme.colors.error,
                )
            }
            TextBodyMedium(text = stringResource(R.string.outlook_export_password_warning))
            ButtonFilled(
                text = stringResource(R.string.outlook_export_start_action),
                onClick = { onEvent(Event.OnStartClick) },
                enabled = state.canStart,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ExportableFolder.label(): String = stringResource(
    R.string.outlook_export_folder_label,
    name,
    pluralStringResource(R.plurals.outlook_export_messages, messageCount, messageCount),
    formatSize(estimatedBytes),
)

@Composable
private fun formatSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)
