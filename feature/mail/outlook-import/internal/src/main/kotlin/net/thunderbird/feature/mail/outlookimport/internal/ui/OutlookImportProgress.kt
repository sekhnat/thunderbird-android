package net.thunderbird.feature.mail.outlookimport.internal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.atom.LinearProgressIndicator
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImport.Status
import net.thunderbird.feature.mail.outlookimport.internal.R
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Event

@Composable
internal fun OutlookImportProgress(
    outlookImport: OutlookImport,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        TextTitleMedium(text = outlookImport.status.text())
        LinearProgressIndicator(
            progress = { outlookImport.progress },
            modifier = Modifier.fillMaxWidth(),
        )
        if (outlookImport.status == Status.FINISHED) {
            Result(outlookImport)
        } else {
            CurrentProgress(outlookImport)
        }
        Problems(outlookImport)
        ProgressButtons(outlookImport.status, onEvent)
    }
}

@Composable
private fun CurrentProgress(outlookImport: OutlookImport) {
    TextBodyLarge(
        text = stringResource(
            R.string.outlook_import_progress,
            outlookImport.processedCount,
            outlookImport.totalCount,
        ),
    )
    outlookImport.currentFolder?.let { folder ->
        TextBodyMedium(text = stringResource(R.string.outlook_import_current_folder, folder.path.last()))
    }
}

@Composable
private fun Result(outlookImport: OutlookImport) {
    TextBodyLarge(
        text = pluralStringResource(
            R.plurals.outlook_import_imported_messages,
            outlookImport.importedCount,
            outlookImport.importedCount,
        ),
    )
    TextBodyMedium(text = stringResource(R.string.outlook_import_result_location))
}

@Composable
private fun Problems(outlookImport: OutlookImport) {
    if (outlookImport.failedCount > 0) {
        TextBodyMedium(
            text = pluralStringResource(
                R.plurals.outlook_import_failed_messages,
                outlookImport.failedCount,
                outlookImport.failedCount,
            ),
            color = BoltTheme.colors.error,
        )
    }
    if (outlookImport.skippedCount > 0) {
        TextBodyMedium(
            text = pluralStringResource(
                R.plurals.outlook_import_skipped_items,
                outlookImport.skippedCount,
                outlookImport.skippedCount,
            ),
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
                text = stringResource(R.string.outlook_import_pause_action),
                onClick = { onEvent(Event.OnPauseClick) },
            )

            Status.PAUSED, Status.STORAGE_FULL, Status.FILE_UNAVAILABLE -> ButtonFilled(
                text = stringResource(R.string.outlook_import_resume_action),
                onClick = { onEvent(Event.OnResumeClick) },
            )

            Status.FINISHED -> Unit
        }
        ButtonOutlined(
            text = stringResource(
                if (status == Status.FINISHED) {
                    R.string.outlook_import_done_action
                } else {
                    R.string.outlook_import_cancel_action
                },
            ),
            onClick = { onEvent(Event.OnCancelClick) },
        )
    }
}

private val OutlookImport.progress: Float
    get() = when {
        status == Status.FINISHED -> 1f
        totalCount == 0 -> 0f
        else -> processedCount.toFloat() / totalCount
    }

@Composable
private fun Status.text(): String = stringResource(
    when (this) {
        Status.WAITING -> R.string.outlook_import_status_waiting
        Status.RUNNING -> R.string.outlook_import_status_running
        Status.PAUSED -> R.string.outlook_import_status_paused
        Status.FINISHED -> R.string.outlook_import_status_finished
        Status.STORAGE_FULL -> R.string.outlook_import_status_storage_full
        Status.FILE_UNAVAILABLE -> R.string.outlook_import_status_file_unavailable
    },
)
