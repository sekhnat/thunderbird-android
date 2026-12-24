package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.Event
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.State

/**
 * Finds the collected addresses, and remembers which of them were chosen.
 */
internal class AddressBrowserViewModel(
    private val addressList: AddressList,
) : BaseViewModel<State, Event, Nothing>(initialState = State()), AddressBrowserContract.ViewModel {
    init {
        viewModelScope.launch {
            addressList.state.collect { addressListState -> updateState { it.copy(addressList = addressListState) } }
        }
        viewModelScope.launch {
            // The addresses have to be loaded again when the list has changed.
            state.map { Triple(it.query, it.isShowingAutomated, it.addressList) }
                .distinctUntilChanged()
                .collectLatest { (query, isShowingAutomated) ->
                    val addresses = addressList.getAddresses(query, includeAutomated = isShowingAutomated)
                    updateState { it.copy(addresses = addresses.toImmutableList()) }
                }
        }
    }

    override fun event(event: Event) {
        when (event) {
            is Event.OnOpen -> updateState {
                it.copy(
                    query = "",
                    isShowingAutomated = false,
                    selectedAddresses = persistentListOf(),
                    field = event.field,
                    addressToRemove = null,
                )
            }

            is Event.OnQueryChange -> updateState { it.copy(query = event.query) }

            is Event.OnShowAutomatedChange -> updateState { it.copy(isShowingAutomated = event.isShowingAutomated) }

            is Event.OnAddressToggle -> toggle(event.address)

            is Event.OnFieldClick -> updateState { it.copy(field = event.field) }

            is Event.OnRemoveClick -> updateState { it.copy(addressToRemove = event.address) }

            Event.OnRemoveConfirmed -> remove()

            Event.OnRemoveDismissed -> updateState { it.copy(addressToRemove = null) }

            Event.OnEnableClick -> viewModelScope.launch { addressList.setEnabled(true) }
        }
    }

    private fun toggle(address: KnownAddress) = updateState { state ->
        val otherAddresses = state.selectedAddresses.filter { it.address != address.address }
        val isSelected = otherAddresses.size < state.selectedAddresses.size
        state.copy(
            selectedAddresses = (if (isSelected) otherAddresses else otherAddresses + address).toImmutableList(),
        )
    }

    private fun remove() {
        val address = state.value.addressToRemove ?: return
        updateState { state ->
            state.copy(
                addressToRemove = null,
                selectedAddresses = state.selectedAddresses.filter { it.address != address.address }.toImmutableList(),
            )
        }
        viewModelScope.launch { addressList.remove(address.address) }
    }
}
