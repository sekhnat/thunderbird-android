package net.thunderbird.feature.mail.download.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownload
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MailDownloadManager
import net.thunderbird.feature.mail.download.MailDownloadSource
import net.thunderbird.feature.mail.download.internal.MIN_FREE_SPACE
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Effect
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Event
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Folder
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.State
import net.thunderbird.feature.mail.folder.FolderId

private const val TAG = "MailDownloadViewModel"

internal class MailDownloadViewModel(
    private val accountId: AccountId,
    private val manager: MailDownloadManager,
    private val source: MailDownloadSource,
    private val logger: Logger,
) : BaseViewModel<State, Event, Effect>(initialState = State.Loading), MailDownloadContract.ViewModel {
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            manager.observe(accountId).collect { download ->
                if (download != null) {
                    loadJob?.cancel()
                    updateState { State.Progress(download) }
                } else if (state.value !is State.Selection) {
                    loadFolders()
                }
            }
        }
    }

    override fun event(event: Event) {
        when (event) {
            is Event.OnFolderClick -> updateFolder(event.id) { it.copy(isSelected = !it.isSelected) }
            is Event.OnMeteredNetworkChange -> updateSelection { it.copy(isMeteredNetworkAllowed = event.isAllowed) }
            Event.OnStartClick -> start()
            Event.OnPauseClick -> viewModelScope.launch { manager.pause(accountId) }
            Event.OnResumeClick -> viewModelScope.launch { manager.resume(accountId) }
            Event.OnCancelClick -> viewModelScope.launch { manager.cancel(accountId) }
            Event.OnBackClick -> emitEffect(Effect.NavigateBack)
        }
    }

    private fun loadFolders() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val downloadableFolders = source.getFolders(accountId)
            val folders = downloadableFolders.folders.map { Folder(it.id, it.name, it.isIncludedByDefault) }
            updateState {
                State.Selection(
                    folders = folders.toImmutableList(),
                    hasFolderWithAllMessages = downloadableFolders.hasFolderWithAllMessages,
                    freeBytes = (source.getFreeSpace() - MIN_FREE_SPACE).coerceAtLeast(0),
                )
            }
            folders.forEach { loadFolderSize(it) }
        }
    }

    private suspend fun loadFolderSize(folder: Folder) {
        try {
            val size = source.getFolderSize(accountId, folder.id)
            updateFolder(folder.id) {
                it.copy(messageCount = size.messageCount, estimatedBytes = size.estimatedBytes)
            }
        } catch (e: MailDownloadException) {
            logger.warn(TAG, e) { "Failed to determine the size of a folder" }
            updateSelection { it.copy(isIncomplete = true) }
        }
    }

    private fun start() {
        val selection = state.value as? State.Selection ?: return
        if (!selection.canStart) return

        val folders = selection.folders.filter { it.isSelected }
            .map { MailDownload.Folder(it.id, it.name, totalCount = it.messageCount ?: 0) }
        viewModelScope.launch { manager.start(accountId, folders, selection.isMeteredNetworkAllowed) }
    }

    private fun updateFolder(id: FolderId, transform: (Folder) -> Folder) {
        updateSelection { selection ->
            val folders = selection.folders.map { if (it.id == id) transform(it) else it }
            selection.copy(folders = folders.toImmutableList())
        }
    }

    private fun updateSelection(transform: (State.Selection) -> State.Selection) {
        updateState { state -> if (state is State.Selection) transform(state) else state }
    }
}
