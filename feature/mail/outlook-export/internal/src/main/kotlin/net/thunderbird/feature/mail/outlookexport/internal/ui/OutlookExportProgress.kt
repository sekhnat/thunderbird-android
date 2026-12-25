package net.thunderbird.feature.mail.outlookexport.internal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExport.Status
import net.thunderbird.feature.mail.outlookexport.internal.R
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Event

@Composable
internal fun OutlookExportProgress(
    outlookExport: OutlookExport,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        TextTitleMedium(text = outlookExport.status.title())
        when {
            outlookExport.status.isActive -> {
                CurrentProgress(outlookExport)
                ButtonOutlined(
                    text = stringResource(R.string.outlook_export_cancel_action),
                    onClick = { onEvent(Event.OnCancelClick) },
                )
            }

            else -> {
                if (outlookExport.status == Status.FINISHED) {
                    Result(outlookExport)
                } else {
                    TextBodyMedium(text = outlookExport.status.explanation())
                }
                ButtonFilled(
                    text = stringResource(R.string.outlook_export_done_action),
                    onClick = { onEvent(Event.OnCancelClick) },
                )
            }
        }
    }
}

@Composable
private fun CurrentProgress(outlookExport: OutlookExport) {
    LinearProgressIndicator(
        progress = { outlookExport.progress },
        modifier = Modifier.fillMaxWidth(),
    )
    TextBodyLarge(
        text = stringResource(
            R.string.outlook_export_progress,
            outlookExport.processedCount,
            outlookExport.totalCount,
        ),
    )
    outlookExport.currentFolder?.let { folder ->
        TextBodyMedium(text = stringResource(R.string.outlook_export_current_folder, folder))
    }
    TextBodyMedium(text = stringResource(R.string.outlook_export_background_notice))
}

@Composable
private fun Result(outlookExport: OutlookExport) {
    TextBodyLarge(
        text = pluralStringResource(
            R.plurals.outlook_export_exported_messages,
            outlookExport.exportedCount,
            outlookExport.exportedCount,
        ),
    )
    if (outlookExport.incompleteCount > 0) {
        TextBodyMedium(
            text = pluralStringResource(
                R.plurals.outlook_export_incomplete_messages,
                outlookExport.incompleteCount,
                outlookExport.incompleteCount,
            ),
        )
    }
    if (outlookExport.failedCount > 0) {
        TextBodyMedium(
            text = pluralStringResource(
                R.plurals.outlook_export_failed_messages,
                outlookExport.failedCount,
                outlookExport.failedCount,
            ),
            color = BoltTheme.colors.error,
        )
    }
    TextBodyMedium(text = stringResource(R.string.outlook_export_how_to_open))
    TextBodyMedium(text = stringResource(R.string.outlook_export_password_warning))
}

private val OutlookExport.progress: Float
    get() = if (totalCount == 0) 0f else processedCount.toFloat() / totalCount

@Composable
private fun Status.title(): String = stringResource(
    when (this) {
        Status.WAITING -> R.string.outlook_export_status_waiting
        Status.DOWNLOADING -> R.string.outlook_export_status_downloading
        Status.RUNNING -> R.string.outlook_export_status_running
        Status.FINISHED -> R.string.outlook_export_status_finished
        Status.STORAGE_FULL, Status.FILE_UNAVAILABLE, Status.INTERRUPTED -> R.string.outlook_export_status_failed
    },
)

@Composable
private fun Status.explanation(): String = stringResource(
    when (this) {
        Status.STORAGE_FULL -> R.string.outlook_export_error_storage_full
        Status.INTERRUPTED -> R.string.outlook_export_error_interrupted
        else -> R.string.outlook_export_error_file_unavailable
    },
)
