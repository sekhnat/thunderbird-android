package net.thunderbird.feature.mail.outlookimport.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.OutlookFile
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImportException
import net.thunderbird.feature.mail.outlookimport.OutlookImportManager
import net.thunderbird.feature.mail.outlookimport.OutlookImportSource
import net.thunderbird.feature.mail.outlookimport.internal.MIN_FREE_SPACE
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Effect
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Error
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Event
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Folder
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.State

private const val TAG = "OutlookImportViewModel"

internal class OutlookImportViewModel(
    private val accountId: AccountId,
    private val manager: OutlookImportManager,
    private val source: OutlookImportSource,
    private val logger: Logger,
) : BaseViewModel<State, Event, Effect>(initialState = State.Loading), OutlookImportContract.ViewModel {
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            manager.observe(accountId).collect { outlookImport ->
                if (outlookImport != null) {
                    loadJob?.cancel()
                    updateState { State.Progress(outlookImport) }
                } else if (state.value !is State.Selection) {
                    showStart()
                }
            }
        }
    }

    override fun event(event: Event) {
        when (event) {
            Event.OnChooseFileClick -> emitEffect(Effect.ChooseFile)
            is Event.OnFileChosen -> openFile(event.uri)
            is Event.OnFolderClick -> toggleFolder(event.id)
            Event.OnStartClick -> start()
            Event.OnPauseClick -> viewModelScope.launch { manager.pause(accountId) }
            Event.OnResumeClick -> viewModelScope.launch { manager.resume(accountId) }
            Event.OnCancelClick -> viewModelScope.launch { manager.cancel(accountId) }
            is Event.OnRemoveClick -> updateStart { it.copy(fileToRemove = event.file) }
            Event.OnRemoveConfirmed -> removeImportedFile()
            Event.OnRemoveDismissed -> updateStart { it.copy(fileToRemove = null) }
            Event.OnBackClick -> goBack()
        }
    }

    private fun showStart(error: Error? = null) = load {
        val importedFiles = source.getImportedFiles(accountId).toImmutableList()
        updateState { State.Start(importedFiles, error = error) }
    }

    private fun openFile(uri: String) = load {
        updateState { State.Loading }
        val result = runCatchingFileErrors { source.openFile(uri) }
        val folders = result.file?.folders.orEmpty()
        if (result.file == null || folders.isEmpty()) {
            source.releaseFile(uri)
            showStart(result.error ?: Error.NO_MESSAGES)
        } else {
            updateState { createSelection(uri, result.file) }
        }
    }

    private fun createSelection(uri: String, file: OutlookFile) = State.Selection(
        fileUri = uri,
        fileId = file.id,
        fileName = file.name,
        folders = file.folders
            .map { Folder(it.id, it.path, it.messageCount, it.estimatedBytes, isSelected = it.isIncludedByDefault) }
            .toImmutableList(),
        freeBytes = (source.getFreeSpace() - MIN_FREE_SPACE).coerceAtLeast(0),
        damagedFolderCount = file.damagedFolderCount,
    )

    private inline fun runCatchingFileErrors(block: () -> OutlookFile): FileResult = try {
        FileResult(file = block())
    } catch (e: OutlookImportException) {
        logger.warn(TAG, e) { "Failed to open the file" }
        FileResult(
            error = when (e) {
                is OutlookImportException.InvalidFile -> Error.INVALID_FILE
                is OutlookImportException.UnsupportedFile -> Error.UNSUPPORTED_FILE
                is OutlookImportException.FileUnavailable -> Error.FILE_UNAVAILABLE
                is OutlookImportException.FileNotOnDevice -> Error.FILE_NOT_ON_DEVICE
            },
        )
    }

    private fun toggleFolder(id: Int) = updateState { state ->
        if (state is State.Selection) {
            val folders = state.folders.map { if (it.id == id) it.copy(isSelected = !it.isSelected) else it }
            state.copy(folders = folders.toImmutableList())
        } else {
            state
        }
    }

    private fun start() {
        val selection = state.value as? State.Selection ?: return
        if (!selection.canStart) return

        val outlookImport = OutlookImport(
            fileUri = selection.fileUri,
            fileId = selection.fileId,
            fileName = selection.fileName,
            folders = selection.folders.filter { it.isSelected }
                .map { OutlookImport.Folder(it.id, it.path, totalCount = it.messageCount) },
        )
        viewModelScope.launch { manager.start(accountId, outlookImport) }
    }

    private fun removeImportedFile() {
        val file = (state.value as? State.Start)?.fileToRemove ?: return
        load {
            updateState { State.Loading }
            source.deleteImportedFile(accountId, file.id)
            showStart()
        }
    }

    private fun goBack() {
        val selection = state.value as? State.Selection
        if (selection == null) {
            emitEffect(Effect.NavigateBack)
        } else {
            source.releaseFile(selection.fileUri)
            showStart()
        }
    }

    private fun load(block: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { block() }
    }

    private fun updateStart(transform: (State.Start) -> State.Start) {
        updateState { state -> if (state is State.Start) transform(state) else state }
    }

    private class FileResult(val file: OutlookFile? = null, val error: Error? = null)
}
