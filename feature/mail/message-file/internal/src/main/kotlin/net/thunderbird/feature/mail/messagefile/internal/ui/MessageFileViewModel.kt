package net.thunderbird.feature.mail.messagefile.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.messagefile.ChosenFolder
import net.thunderbird.feature.mail.messagefile.MessageFileSource
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.CopyResult
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Dialog
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Effect
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Event
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.State

internal class MessageFileViewModel(
    private val uri: String,
    private val source: MessageFileSource,
) : BaseViewModel<State, Event, Effect>(initialState = State()), MessageFileContract.ViewModel {
    private val openJob = viewModelScope.launch {
        when (val outcome = source.open(uri)) {
            is Outcome.Success -> {
                val hasAccounts = source.getAccounts().isNotEmpty()
                updateState { it.copy(file = outcome.data, hasAccounts = hasAccounts) }
            }

            is Outcome.Failure -> updateState { it.copy(error = outcome.error) }
        }
    }

    override fun event(event: Event) {
        when (event) {
            Event.OnCopyClick -> chooseAccount()
            is Event.OnAccountClick -> chooseFolder(event.accountId)
            is Event.OnFolderChosen -> onFolderChosen(event.folder)
            Event.OnUploadConfirmed -> (state.value.dialog as? Dialog.ConfirmUpload)?.let { copy(it.folder) }
            Event.OnDialogDismissed -> updateState { it.copy(dialog = null) }
            Event.OnCopyResultShown -> updateState { it.copy(copyResult = null) }
        }
    }

    private fun chooseAccount() {
        viewModelScope.launch {
            val accounts = source.getAccounts()
            val singleAccount = accounts.singleOrNull()
            if (singleAccount != null) {
                chooseFolder(singleAccount.id)
            } else {
                updateState { it.copy(dialog = Dialog.ChooseAccount(accounts.toImmutableList())) }
            }
        }
    }

    private fun chooseFolder(accountId: AccountId) {
        updateState { it.copy(dialog = null) }
        emitEffect(Effect.ChooseFolder(accountId))
    }

    private fun onFolderChosen(folder: ChosenFolder) {
        viewModelScope.launch {
            // This screen could have been recreated while the user was choosing a folder.
            openJob.join()
            if (source.isUploadNeeded(folder.accountId, folder.folderId)) {
                updateState { it.copy(dialog = Dialog.ConfirmUpload(folder)) }
            } else {
                copy(folder)
            }
        }
    }

    private fun copy(folder: ChosenFolder) {
        val file = state.value.file ?: return
        updateState { it.copy(dialog = null, isCopying = true) }
        viewModelScope.launch {
            val isSuccessful = source.copyToFolder(file, folder.accountId, folder.folderId)
            updateState { it.copy(isCopying = false, copyResult = CopyResult(folder.name, isSuccessful)) }
        }
    }

    public override fun onCleared() {
        state.value.file?.let(source::close)
    }
}
