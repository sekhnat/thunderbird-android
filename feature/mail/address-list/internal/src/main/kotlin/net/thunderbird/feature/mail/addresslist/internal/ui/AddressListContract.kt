package net.thunderbird.feature.mail.addresslist.internal.ui

import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.internal.AddressExportOptions
import net.thunderbird.feature.mail.addresslist.internal.AddressExportProgress
import net.thunderbird.feature.mail.addresslist.internal.AddressExportResult

internal interface AddressListContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property addressList The state of the list, or `null` while it is loading.
     * @property exportOptions The options to choose before exporting, or `null` if the user isn't asked for them.
     * @property exportProgress The number of exported emails, or `null` if there is nothing to display.
     * @property exportResult The result of the last export until it was displayed.
     */
    data class State(
        val addressList: AddressListState? = null,
        val exportOptions: AddressExportOptions? = null,
        val isExporting: Boolean = false,
        val exportProgress: AddressExportProgress? = null,
        val exportResult: AddressExportResult? = null,
    ) {
        val canExport: Boolean
            get() = addressList != null && addressList.isEnabled && !addressList.isUpdating &&
                addressList.addressCount > 0 && !isExporting
    }

    sealed interface Event {
        data class OnEnabledChange(val isEnabled: Boolean) : Event
        data object OnRebuildClick : Event
        data object OnClearClick : Event
        data object OnExportClick : Event
        data class OnExportOptionsChange(val options: AddressExportOptions) : Event
        data object OnExportConfirmed : Event
        data object OnExportDismissed : Event

        /**
         * @property options The options of [Effect.ChooseExportFile]. The view model doesn't keep them, because the
         *   app can be closed while the user chooses a file.
         */
        data class OnExportFileChosen(val fileUri: String, val options: AddressExportOptions) : Event
        data object OnExportResultShown : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data class ChooseExportFile(val suggestedName: String, val options: AddressExportOptions) : Effect
        data object NavigateBack : Effect
    }
}
