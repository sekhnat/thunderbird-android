package net.thunderbird.feature.mail.addresslist.internal.ui

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.RecipientField

internal interface AddressBrowserContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Nothing>

    /**
     * @property addressList The state of the whole list, or `null` while it is loading.
     * @property addresses The addresses that match [query], or `null` while these are loading.
     * @property selectedAddresses The chosen addresses in the order they were chosen. They don't have to match [query].
     * @property addressToRemove The address to ask about before removing it.
     */
    data class State(
        val addressList: AddressListState? = null,
        val query: String = "",
        val isShowingAutomated: Boolean = false,
        val addresses: ImmutableList<KnownAddress>? = null,
        val selectedAddresses: ImmutableList<KnownAddress> = persistentListOf(),
        val field: RecipientField = RecipientField.TO,
        val addressToRemove: KnownAddress? = null,
    )

    sealed interface Event {
        /**
         * Starts choosing addresses again.
         */
        data class OnOpen(val field: RecipientField) : Event
        data class OnQueryChange(val query: String) : Event
        data class OnShowAutomatedChange(val isShowingAutomated: Boolean) : Event
        data class OnAddressToggle(val address: KnownAddress) : Event
        data class OnFieldClick(val field: RecipientField) : Event
        data class OnRemoveClick(val address: KnownAddress) : Event
        data object OnRemoveConfirmed : Event
        data object OnRemoveDismissed : Event
        data object OnEnableClick : Event
    }
}
