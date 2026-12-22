package net.thunderbird.feature.mail.download.internal.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import net.thunderbird.components.ui.bolt.atom.LinearProgressIndicator
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.molecule.input.CheckboxInput
import net.thunderbird.components.ui.bolt.molecule.input.SwitchInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.download.MailDownload
import net.thunderbird.feature.mail.download.MailDownload.Status
import net.thunderbird.feature.mail.download.internal.R
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Event
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Folder
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.State

@Composable
internal fun MailDownloadContent(
    state: State,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val contentModifier = modifier.fillMaxSize().padding(contentPadding)
    when (state) {
        State.Loading -> LoadingView(modifier = contentModifier)
        is State.Selection -> SelectionContent(state, onEvent, contentModifier)
        is State.Progress -> ProgressContent(state.download, onEvent, contentModifier)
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
                    TextBodyMedium(text = stringResource(R.string.mail_download_description))
                    if (state.hasFolderWithAllMessages) {
                        TextBodyMedium(text = stringResource(R.string.mail_download_all_mail_notice))
                    }
                }
            }
            items(items = state.folders, key = { it.id.toString() }) { folder ->
                CheckboxInput(
                    text = folder.label(),
                    checked = folder.isSelected,
                    onCheckedChange = { onEvent(Event.OnFolderClick(folder.id)) },
                )
            }
            item {
                SwitchInput(
                    text = stringResource(R.string.mail_download_metered_network_label),
                    checked = state.isMeteredNetworkAllowed,
                    onCheckedChange = { onEvent(Event.OnMeteredNetworkChange(it)) },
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
                R.string.mail_download_summary,
                pluralStringResource(R.plurals.mail_download_messages, state.messageCount, state.messageCount),
                formatSize(state.estimatedBytes),
            ),
        )
        TextBodyMedium(text = stringResource(R.string.mail_download_free_space, formatSize(state.freeBytes)))
        if (state.isSpaceLow) {
            TextBodyMedium(
                text = stringResource(R.string.mail_download_low_space_warning),
                color = BoltTheme.colors.error,
            )
        }
        if (state.isIncomplete) {
            TextBodyMedium(text = stringResource(R.string.mail_download_incomplete_sizes_notice))
        }
        ButtonFilled(
            text = stringResource(R.string.mail_download_start_action),
            onClick = { onEvent(Event.OnStartClick) },
            enabled = state.canStart,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProgressContent(download: MailDownload, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        TextTitleMedium(text = download.statusText())
        LinearProgressIndicator(
            progress = { download.progress },
            modifier = Modifier.fillMaxWidth(),
        )
        TextBodyLarge(
            text = stringResource(R.string.mail_download_progress, download.processedCount, download.totalCount),
        )
        download.currentFolder?.let { folder ->
            TextBodyMedium(text = stringResource(R.string.mail_download_current_folder, folder.name))
        }
        ProblemNotices(download)
        ProgressButtons(download.status, onEvent)
    }
}

@Composable
private fun ProblemNotices(download: MailDownload) {
    if (download.failedCount > 0) {
        TextBodyMedium(
            text = pluralStringResource(
                R.plurals.mail_download_failed_messages,
                download.failedCount,
                download.failedCount,
            ),
        )
    }
    val skippedFolders = download.folders.filter { it.isSkipped }
    if (skippedFolders.isNotEmpty()) {
        TextBodyMedium(
            text = stringResource(R.string.mail_download_skipped_folders, skippedFolders.joinToString { it.name }),
        )
    }
}

@Composable
private fun ProgressButtons(status: Status, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        when (status) {
            Status.WAITING, Status.RUNNING -> ButtonFilled(
                text = stringResource(R.string.mail_download_pause_action),
                onClick = { onEvent(Event.OnPauseClick) },
            )

            Status.PAUSED, Status.STORAGE_FULL, Status.LOGIN_FAILED -> ButtonFilled(
                text = stringResource(R.string.mail_download_resume_action),
                onClick = { onEvent(Event.OnResumeClick) },
            )

            Status.FINISHED -> Unit
        }
        ButtonOutlined(
            text = stringResource(
                if (status == Status.FINISHED) {
                    R.string.mail_download_done_action
                } else {
                    R.string.mail_download_cancel_action
                },
            ),
            onClick = { onEvent(Event.OnCancelClick) },
        )
    }
}

private val MailDownload.progress: Float
    get() = when {
        status == Status.FINISHED -> 1f
        totalCount == 0 -> 0f
        else -> processedCount.toFloat() / totalCount
    }

@Composable
private fun MailDownload.statusText(): String = when (status) {
    Status.WAITING -> if (isMeteredNetworkAllowed) {
        stringResource(R.string.mail_download_status_waiting)
    } else {
        stringResource(R.string.mail_download_status_waiting_for_wifi)
    }

    Status.RUNNING -> stringResource(R.string.mail_download_status_running)

    Status.PAUSED -> stringResource(R.string.mail_download_status_paused)

    Status.FINISHED -> stringResource(R.string.mail_download_status_finished)

    Status.STORAGE_FULL -> stringResource(R.string.mail_download_status_storage_full)

    Status.LOGIN_FAILED -> stringResource(R.string.mail_download_status_login_failed)
}

@Composable
private fun Folder.label(): String {
    return if (messageCount == null) {
        name
    } else {
        stringResource(
            R.string.mail_download_folder_label,
            name,
            pluralStringResource(R.plurals.mail_download_messages, messageCount, messageCount),
            formatSize(estimatedBytes),
        )
    }
}

@Composable
private fun formatSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)
