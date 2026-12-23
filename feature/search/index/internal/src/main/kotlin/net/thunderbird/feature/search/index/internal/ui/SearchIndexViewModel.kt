package net.thunderbird.feature.search.index.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.search.index.SearchIndexManager
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.Effect
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.Event
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.State

internal class SearchIndexViewModel(
    private val manager: SearchIndexManager,
) : BaseViewModel<State, Event, Effect>(initialState = State()), SearchIndexContract.ViewModel {
    init {
        viewModelScope.launch {
            manager.observe().collect { index -> updateState { it.copy(index = index) } }
        }
    }

    override fun event(event: Event) {
        when (event) {
            Event.OnRebuildClick -> viewModelScope.launch { manager.rebuild() }
            Event.OnCancelClick -> viewModelScope.launch { manager.cancel() }
            Event.OnBackClick -> emitEffect(Effect.NavigateBack)
        }
    }
}
