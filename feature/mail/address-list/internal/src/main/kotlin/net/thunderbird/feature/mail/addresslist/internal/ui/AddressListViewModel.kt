package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.internal.AddressExportFormat
import net.thunderbird.feature.mail.addresslist.internal.AddressExportOptions
import net.thunderbird.feature.mail.addresslist.internal.AddressExporter
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Effect
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Event
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.State

internal class AddressListViewModel(
    private val addressList: AddressList,
    private val addressExporter: AddressExporter,
    private val clock: Clock,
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

            Event.OnExportClick -> updateState {
                if (it.canExport) it.copy(exportOptions = AddressExportOptions()) else it
            }

            is Event.OnExportOptionsChange -> updateState {
                if (it.exportOptions != null) it.copy(exportOptions = event.options) else it
            }

            Event.OnExportConfirmed -> chooseExportFile()

            Event.OnExportDismissed -> updateState { it.copy(exportOptions = null) }

            is Event.OnExportFileChosen -> export(event.fileUri, event.options)

            Event.OnExportResultShown -> updateState { it.copy(exportResult = null) }

            Event.OnBackClick -> emitEffect(Effect.NavigateBack)
        }
    }

    private fun chooseExportFile() {
        val options = state.value.exportOptions ?: return
        updateState { it.copy(exportOptions = null) }
        emitEffect(Effect.ChooseExportFile(suggestFileName(options.format), options))
    }

    private fun suggestFileName(format: AddressExportFormat): String {
        val date = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        return "${format.fileName}-$date.${format.fileExtension}"
    }

    private fun export(fileUri: String, options: AddressExportOptions) {
        if (state.value.isExporting) return

        updateState { it.copy(isExporting = true, exportResult = null) }
        viewModelScope.launch {
            val result = addressExporter.export(fileUri, options) { progress ->
                updateState { it.copy(exportProgress = progress) }
            }
            updateState { it.copy(isExporting = false, exportProgress = null, exportResult = result) }
        }
    }
}
