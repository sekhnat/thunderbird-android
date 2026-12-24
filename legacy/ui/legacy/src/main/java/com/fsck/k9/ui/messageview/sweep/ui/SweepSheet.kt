package com.fsck.k9.ui.messageview.sweep.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.fsck.k9.controller.SweepRange
import com.fsck.k9.ui.R
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Event
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Sweep
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.RadioGroup
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleLarge
import net.thunderbird.components.ui.bolt.organism.ModalBottomSheet
import net.thunderbird.components.ui.bolt.theme.BoltTheme

/**
 * Lets the user choose which messages of a sender to remove, and where to move them to.
 */
@Composable
internal fun SweepSheet(sweep: Sweep, onEvent: (Event) -> Unit) {
    ModalBottomSheet(onDismissRequest = { onEvent(Event.OnDismiss) }, skipPartiallyExpanded = true) {
        SweepContent(sweep, onEvent)
    }
}

@Composable
internal fun SweepContent(sweep: Sweep, onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
    ) {
        TextTitleLarge(text = stringResource(R.string.sweep_title))
        TextBodyMedium(text = stringResource(R.string.sweep_description, sweep.senderAddress))
        RadioGroup(
            onClick = { onEvent(Event.OnRangeClick(it)) },
            options = SweepRange.entries.toImmutableList(),
            optionTitle = { range ->
                resources.getString(
                    when (range) {
                        SweepRange.ALL -> R.string.sweep_range_all
                        SweepRange.ALL_BUT_NEWEST -> R.string.sweep_range_all_but_newest
                        SweepRange.OLDER_THAN_10_DAYS -> R.string.sweep_range_older_than_10_days
                    },
                    sweep.messageCounts[range] ?: 0,
                )
            },
            selectedOption = sweep.range,
        )
        if (sweep.isMovable) DestinationOptions(sweep, onEvent)
        ConfirmButton(sweep, onEvent)
    }
}

private enum class DestinationOption {
    DELETE,
    MOVE,
}

@Composable
private fun DestinationOptions(sweep: Sweep, onEvent: (Event) -> Unit) {
    val resources = LocalResources.current
    TextBodyMedium(text = stringResource(R.string.sweep_destination))
    RadioGroup(
        onClick = { option ->
            onEvent(if (option == DestinationOption.DELETE) Event.OnDeleteClick else Event.OnChooseFolderClick)
        },
        options = DestinationOption.entries.toImmutableList(),
        optionTitle = { option ->
            when {
                option == DestinationOption.MOVE && sweep.destination != null ->
                    resources.getString(R.string.sweep_destination_folder, sweep.destination.name)

                option == DestinationOption.MOVE -> resources.getString(R.string.sweep_destination_choose_folder)

                sweep.isDeletedPermanently -> resources.getString(R.string.sweep_destination_delete)

                else -> resources.getString(R.string.sweep_destination_trash)
            }
        },
        selectedOption = if (sweep.destination == null) DestinationOption.DELETE else DestinationOption.MOVE,
    )
}

@Composable
private fun ConfirmButton(sweep: Sweep, onEvent: (Event) -> Unit) {
    val textResId = if (sweep.destination == null) R.plurals.sweep_confirm_delete else R.plurals.sweep_confirm_move
    ButtonFilled(
        text = pluralStringResource(textResId, sweep.messageCount, sweep.messageCount),
        onClick = { onEvent(Event.OnConfirmClick) },
        enabled = sweep.messageCount > 0,
        modifier = Modifier.fillMaxWidth(),
    )
}
