package net.thunderbird.feature.mail.addresslist.internal.ui

import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.addresslist.AddressListState

internal interface AddressListContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property addressList The state of the list, or `null` while it is loading.
     */
    data class State(val addressList: AddressListState? = null)

    sealed interface Event {
        data class OnEnabledChange(val isEnabled: Boolean) : Event
        data object OnRebuildClick : Event
        data object OnClearClick : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data object NavigateBack : Effect
    }
}
