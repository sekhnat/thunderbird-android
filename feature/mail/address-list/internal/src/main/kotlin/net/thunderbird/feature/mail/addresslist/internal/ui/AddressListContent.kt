package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.molecule.input.SwitchInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.internal.R
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Event
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.State

@Composable
internal fun AddressListContent(
    state: State,
    onShowAddressesClick: () -> Unit,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val contentModifier = modifier.fillMaxSize().padding(contentPadding)
    if (state.addressList == null) {
        LoadingView(modifier = contentModifier)
    } else {
        AddressListSettings(state, state.addressList, onShowAddressesClick, onEvent, contentModifier)
    }
    state.exportOptions?.let { AddressExportDialog(it, onEvent) }
}

@Composable
private fun AddressListSettings(
    state: State,
    addressList: AddressListState,
    onShowAddressesClick: () -> Unit,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
    ) {
        SwitchInput(
            text = stringResource(R.string.address_list_enabled_label),
            checked = addressList.isEnabled,
            onCheckedChange = { onEvent(Event.OnEnabledChange(it)) },
            contentPadding = PaddingValues(),
        )
        TextBodyMedium(text = stringResource(R.string.address_list_description))
        TextBodyLarge(
            text = if (addressList.isUpdating) {
                stringResource(R.string.address_list_updating)
            } else {
                pluralStringResource(
                    R.plurals.address_list_count,
                    addressList.addressCount,
                    addressList.addressCount,
                )
            },
        )
        ButtonFilled(
            text = stringResource(R.string.address_list_show_action),
            onClick = onShowAddressesClick,
            enabled = addressList.addressCount > 0 && addressList.isEnabled,
        )
        ButtonOutlined(
            text = stringResource(R.string.address_list_export_action),
            onClick = { onEvent(Event.OnExportClick) },
            enabled = state.canExport,
        )
        state.exportProgress?.let {
            TextBodyMedium(
                text = stringResource(R.string.address_list_export_progress, it.processedCount, it.totalCount),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double)) {
            ButtonOutlined(
                text = stringResource(R.string.address_list_rebuild_action),
                onClick = { onEvent(Event.OnRebuildClick) },
                enabled = addressList.isEnabled && !addressList.isUpdating,
            )
            ButtonOutlined(
                text = stringResource(R.string.address_list_clear_action),
                onClick = { onEvent(Event.OnClearClick) },
                enabled = addressList.addressCount > 0 && !addressList.isUpdating,
            )
        }
        TextBodyMedium(text = stringResource(R.string.address_list_actions_description))
    }
}
