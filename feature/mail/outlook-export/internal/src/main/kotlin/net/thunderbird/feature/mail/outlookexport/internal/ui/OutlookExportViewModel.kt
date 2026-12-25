package net.thunderbird.feature.mail.outlookexport.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExportManager
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Effect
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Event
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Folder
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.State

internal class OutlookExportViewModel(
    private val accountId: AccountId,
    private val manager: OutlookExportManager,
    private val source: OutlookExportSource,
) : BaseViewModel<State, Event, Effect>(initialState = State.Loading), OutlookExportContract.ViewModel {
    private var loadJob: Job? = null

    /** The choices of the user, which are kept when the folders are loaded again. */
    private val selection = mutableMapOf<FolderId, Boolean>()
    private var isCompletingMessages = true

    init {
        viewModelScope.launch {
            manager.observe(accountId).collect { outlookExport ->
                loadJob?.cancel()
                if (outlookExport != null) {
                    updateState { State.Progress(outlookExport) }
                } else {
                    updateState { State.Loading }
                    loadFolders()
                }
            }
        }
    }

    override fun event(event: Event) {
        when (event) {
            Event.OnResume -> if (state.value is State.Selection) loadFolders()

            is Event.OnFolderClick -> toggleFolder(event.id)

            is Event.OnCompleteMessagesChange -> {
                isCompletingMessages = event.isCompletingMessages
                updateSelection { it.copy(isCompletingMessages = event.isCompletingMessages) }
            }

            Event.OnStartClick -> {
                if ((state.value as? State.Selection)?.canStart == true) {
                    emitEffect(Effect.ChooseFile(source.suggestFileName(accountId)))
                }
            }

            is Event.OnFileChosen -> start(event.uri)

            Event.OnCancelClick -> viewModelScope.launch { manager.cancel(accountId) }
        }
    }

    private fun loadFolders() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val folders = source.getFolders(accountId)
                .map { Folder(it, isSelected = selection[it.id] ?: it.isIncludedByDefault) }
                .toImmutableList()
            updateState { State.Selection(folders, isCompletingMessages) }
        }
    }

    private fun toggleFolder(id: FolderId) = updateSelection { state ->
        val folders = state.folders.map { folder ->
            if (folder.folder.id == id) {
                selection[id] = !folder.isSelected
                folder.copy(isSelected = !folder.isSelected)
            } else {
                folder
            }
        }
        state.copy(folders = folders.toImmutableList())
    }

    private fun start(uri: String) {
        val selection = state.value as? State.Selection
        if (selection == null || !selection.canStart) {
            // The app was closed while the user was choosing the file, so the selected folders are no longer known.
            source.deleteFile(uri)
            return
        }

        val outlookExport = OutlookExport(
            fileUri = uri,
            folderIds = selection.folders.filter { it.isSelected }.map { it.folder.id },
            isCompletingMessages = selection.isCompletingMessages && selection.incompleteCount > 0,
        )
        viewModelScope.launch { manager.start(accountId, outlookExport) }
    }

    private fun updateSelection(transform: (State.Selection) -> State.Selection) {
        updateState { state -> if (state is State.Selection) transform(state) else state }
    }
}
