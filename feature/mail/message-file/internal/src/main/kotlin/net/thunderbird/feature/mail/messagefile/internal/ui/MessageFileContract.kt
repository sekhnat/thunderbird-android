package net.thunderbird.feature.mail.messagefile.internal.ui

import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.messagefile.ChosenFolder
import net.thunderbird.feature.mail.messagefile.MessageFile
import net.thunderbird.feature.mail.messagefile.MessageFileError
import net.thunderbird.feature.mail.messagefile.MessageFileSource

internal interface MessageFileContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property file The opened file, or `null` while it is loading or if there is an [error].
     * @property hasAccounts Whether there is an account the message can be copied to.
     * @property copyResult The result of copying the message that the user hasn't seen yet.
     */
    data class State(
        val file: MessageFile? = null,
        val error: MessageFileError? = null,
        val hasAccounts: Boolean = false,
        val dialog: Dialog? = null,
        val isCopying: Boolean = false,
        val copyResult: CopyResult? = null,
    ) {
        val canCopy: Boolean get() = file != null && hasAccounts && !isCopying
    }

    sealed interface Dialog {
        data class ChooseAccount(val accounts: ImmutableList<MessageFileSource.Account>) : Dialog
        data class ConfirmUpload(val folder: ChosenFolder) : Dialog
    }

    data class CopyResult(val folderName: String, val isSuccessful: Boolean)

    sealed interface Event {
        data object OnCopyClick : Event
        data class OnAccountClick(val accountId: AccountId) : Event
        data class OnFolderChosen(val folder: ChosenFolder) : Event
        data object OnUploadConfirmed : Event
        data object OnDialogDismissed : Event
        data object OnCopyResultShown : Event
    }

    sealed interface Effect {
        data class ChooseFolder(val accountId: AccountId) : Effect
    }
}
