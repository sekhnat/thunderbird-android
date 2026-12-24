package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import net.thunderbird.components.ui.bolt.atom.Checkbox
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlined
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.molecule.input.SwitchInput
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.internal.R
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.Event
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.State

/**
 * @param isSelectable Whether more than one address can be chosen.
 */
@Composable
internal fun AddressBrowserContent(
    state: State,
    isSelectable: Boolean,
    onAddressClick: (KnownAddress) -> Unit,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.addressList == null -> LoadingView(modifier = modifier.fillMaxSize())
        !state.addressList.isEnabled -> DisabledView(onEvent, modifier)
        else -> AddressBrowser(state, isSelectable, onAddressClick, onEvent, modifier)
    }
    state.addressToRemove?.let { RemoveDialog(it, onEvent) }
}

@Composable
private fun DisabledView(onEvent: (Event) -> Unit, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
        modifier = modifier.fillMaxSize().padding(BoltTheme.spacings.double),
    ) {
        TextBodyLarge(text = stringResource(R.string.address_list_disabled))
        ButtonOutlined(
            text = stringResource(R.string.address_list_enable_action),
            onClick = { onEvent(Event.OnEnableClick) },
        )
    }
}

@Composable
private fun AddressBrowser(
    state: State,
    isSelectable: Boolean,
    onAddressClick: (KnownAddress) -> Unit,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TextFieldOutlined(
            value = state.query,
            onValueChange = { onEvent(Event.OnQueryChange(it)) },
            label = stringResource(R.string.address_list_search_label),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BoltTheme.spacings.double),
        )
        SwitchInput(
            text = stringResource(R.string.address_list_show_automated_label),
            checked = state.isShowingAutomated,
            onCheckedChange = { onEvent(Event.OnShowAutomatedChange(it)) },
            contentPadding = PaddingValues(
                horizontal = BoltTheme.spacings.double,
                vertical = BoltTheme.spacings.default,
            ),
        )
        if (state.addressList?.isUpdating == true) Notice(stringResource(R.string.address_list_updating))
        if (state.addresses?.isEmpty() == true) Notice(stringResource(R.string.address_list_empty))

        val selectedAddresses = state.selectedAddresses.map { it.address }.toSet()
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(state.addresses.orEmpty(), key = { it.address }) { address ->
                AddressListItem(
                    address = address,
                    isSelected = if (isSelectable) address.address in selectedAddresses else null,
                    onClick = { onAddressClick(address) },
                    onRemoveClick = { onEvent(Event.OnRemoveClick(address)) },
                )
            }
        }
    }
}

@Composable
private fun Notice(text: String) {
    TextBodyMedium(text = text, modifier = Modifier.padding(horizontal = BoltTheme.spacings.double))
}

/**
 * @param isSelected `null` if the address can't be selected.
 */
@Composable
private fun AddressListItem(
    address: KnownAddress,
    isSelected: Boolean?,
    onClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = BoltTheme.sizes.minTouchTarget)
            .padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.half),
    ) {
        if (isSelected != null) Checkbox(checked = isSelected, onCheckedChange = { onClick() })
        Column(modifier = Modifier.weight(1f)) {
            TextBodyLarge(
                text = address.name ?: address.address,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (address.name != null) {
                TextBodyMedium(
                    text = address.address,
                    color = BoltTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ButtonIcon(
            onClick = onRemoveClick,
            imageVector = Icons.Outlined.Delete,
            contentDescription = stringResource(R.string.address_list_remove_description, address.address),
        )
    }
}

@Composable
private fun RemoveDialog(address: KnownAddress, onEvent: (Event) -> Unit) {
    AlertDialog(
        title = stringResource(R.string.address_list_remove_title),
        text = stringResource(R.string.address_list_remove_message, address.address),
        confirmText = stringResource(R.string.address_list_remove_action),
        onConfirmClick = { onEvent(Event.OnRemoveConfirmed) },
        dismissText = stringResource(R.string.address_list_cancel_action),
        onDismissClick = { onEvent(Event.OnRemoveDismissed) },
        onDismissRequest = { onEvent(Event.OnRemoveDismissed) },
    )
}
