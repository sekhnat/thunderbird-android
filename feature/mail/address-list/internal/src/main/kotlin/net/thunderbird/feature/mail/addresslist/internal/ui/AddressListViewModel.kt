package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Effect
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Event
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.State

internal class AddressListViewModel(
    private val addressList: AddressList,
) : BaseViewModel<State, Event, Effect>(initialState = State()), AddressListContract.ViewModel {
    init {
        viewModelScope.launch {
            addressList.state.collect { addressListState -> updateState { it.copy(addressList = addressListState) } }
        }
    }

    override fun event(event: Event) {
        when (event) {
            is Event.OnEnabledChange -> viewModelScope.launch { addressList.setEnabled(event.isEnabled) }
            Event.OnRebuildClick -> viewModelScope.launch { addressList.rebuild() }
            Event.OnClearClick -> viewModelScope.launch { addressList.clear() }
            Event.OnBackClick -> emitEffect(Effect.NavigateBack)
        }
    }
}
