package net.thunderbird.feature.search.index.internal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.search.index.SearchIndex
import net.thunderbird.feature.search.index.internal.R
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.Event
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.State

@Composable
internal fun SearchIndexContent(
    state: State,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val contentModifier = modifier.fillMaxSize().padding(contentPadding)
    val index = state.index
    if (index == null) {
        LoadingView(modifier = contentModifier)
    } else {
        IndexContent(index, onEvent, contentModifier)
    }
}

@Composable
private fun IndexContent(index: SearchIndex, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        TextBodyMedium(text = stringResource(R.string.search_index_description))
        TextTitleMedium(
            text = pluralStringResource(
                R.plurals.search_index_indexed_emails,
                index.messageCount,
                index.indexedCount,
                index.messageCount,
            ),
        )

        val progress = index.progress
        if (progress == null) {
            RebuildContent(index, onEvent)
        } else {
            ProgressContent(progress, onEvent)
        }
    }
}

@Composable
private fun RebuildContent(index: SearchIndex, onEvent: (Event) -> Unit) {
    if (index.missingCount > 0) {
        TextBodyMedium(text = stringResource(R.string.search_index_incomplete_notice))
    }
    ButtonFilled(
        text = stringResource(R.string.search_index_rebuild_action),
        onClick = { onEvent(Event.OnRebuildClick) },
        enabled = index.messageCount > 0,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProgressContent(progress: SearchIndex.Progress, onEvent: (Event) -> Unit) {
    SearchIndexProgress(
        title = stringResource(
            if (progress.isRunning) R.string.search_index_status_running else R.string.search_index_status_waiting,
        ),
        progress = progress,
    )
    TextBodyMedium(text = stringResource(R.string.search_index_background_notice))
    ButtonOutlined(
        text = stringResource(R.string.search_index_cancel_action),
        onClick = { onEvent(Event.OnCancelClick) },
    )
}

@Composable
internal fun SearchIndexProgress(
    title: String,
    progress: SearchIndex.Progress,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
    ) {
        TextBodyLarge(text = title)
        LinearProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier.fillMaxWidth(),
        )
        TextBodyMedium(
            text = pluralStringResource(
                R.plurals.search_index_progress,
                progress.totalCount,
                progress.processedCount,
                progress.totalCount,
                progress.percentage,
            ),
        )
    }
}
