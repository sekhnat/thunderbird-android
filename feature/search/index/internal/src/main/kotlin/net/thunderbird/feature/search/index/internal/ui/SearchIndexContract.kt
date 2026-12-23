package net.thunderbird.feature.search.index.internal.ui

import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.search.index.SearchIndex

internal interface SearchIndexContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property index Is `null` until it has been loaded.
     */
    data class State(val index: SearchIndex? = null)

    sealed interface Event {
        data object OnRebuildClick : Event
        data object OnCancelClick : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data object NavigateBack : Effect
    }
}
