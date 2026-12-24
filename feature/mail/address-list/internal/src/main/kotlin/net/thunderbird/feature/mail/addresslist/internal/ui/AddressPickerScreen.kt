package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonSegmentedSingleChoice
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.ui.contract.mvi.observeWithoutEffect
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.RecipientField
import net.thunderbird.feature.mail.addresslist.internal.R
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.Event
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.State
import org.koin.compose.viewmodel.koinViewModel

/**
 * Lets the user choose the recipients of a message.
 *
 * @param field The field that is selected at first.
 */
@Composable
internal fun AddressPickerScreen(
    field: RecipientField,
    onChooseAddresses: (List<KnownAddress>, RecipientField) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddressBrowserContract.ViewModel = koinViewModel<AddressBrowserViewModel>(),
) {
    val (state, dispatch) = viewModel.observeWithoutEffect()
    var isOpened by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Keeps the selection when the screen is recreated.
        if (!isOpened) dispatch(Event.OnOpen(field))
        isOpened = true
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding(),
        ) {
            TopAppBarWithBackButton(
                title = stringResource(R.string.address_list_picker_title),
                onBackClick = onBack,
            )
            AddressBrowserContent(
                state = state.value,
                isSelectable = true,
                onAddressClick = { dispatch(Event.OnAddressToggle(it)) },
                onEvent = dispatch,
                modifier = Modifier.weight(1f),
            )
            if (state.value.selectedAddresses.isNotEmpty()) {
                AddButton(state.value, onFieldClick = { dispatch(Event.OnFieldClick(it)) }, onChooseAddresses)
            }
        }
    }
}

@Composable
private fun AddButton(
    state: State,
    onFieldClick: (RecipientField) -> Unit,
    onChooseAddresses: (List<KnownAddress>, RecipientField) -> Unit,
) {
    val resources = LocalResources.current
    val count = state.selectedAddresses.size
    Column(modifier = Modifier.padding(BoltTheme.spacings.double)) {
        ButtonSegmentedSingleChoice(
            onClick = onFieldClick,
            options = RecipientField.entries.toImmutableList(),
            optionTitle = { field ->
                resources.getString(
                    when (field) {
                        RecipientField.TO -> R.string.address_list_field_to
                        RecipientField.CC -> R.string.address_list_field_cc
                        RecipientField.BCC -> R.string.address_list_field_bcc
                    },
                )
            },
            selectedOption = state.field,
            modifier = Modifier.fillMaxWidth(),
        )
        ButtonFilled(
            text = pluralStringResource(R.plurals.address_list_add_action, count, count),
            onClick = { onChooseAddresses(state.selectedAddresses, state.field) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
