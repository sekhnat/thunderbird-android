package net.thunderbird.feature.mail.download.internal.ui

import androidx.compose.runtime.Stable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.download.MailDownload
import net.thunderbird.feature.mail.folder.FolderId

internal interface MailDownloadContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    sealed interface State {
        data object Loading : State

        /**
         * The user selects what to download.
         *
         * @property freeBytes The storage space that can be used for messages.
         * @property isIncomplete Whether the size of some folders couldn't be determined.
         */
        @Stable
        data class Selection(
            val folders: ImmutableList<Folder> = persistentListOf(),
            val hasFolderWithAllMessages: Boolean = false,
            val isMeteredNetworkAllowed: Boolean = false,
            val freeBytes: Long = 0,
            val isIncomplete: Boolean = false,
        ) : State {
            private val selectedFolders get() = folders.filter { it.isSelected }
            val canStart: Boolean get() = selectedFolders.isNotEmpty()
            val messageCount: Int get() = selectedFolders.sumOf { it.messageCount ?: 0 }
            val estimatedBytes: Long get() = selectedFolders.sumOf { it.estimatedBytes }
            val isSpaceLow: Boolean get() = estimatedBytes > freeBytes
        }

        @Stable
        data class Progress(val download: MailDownload) : State
    }

    /**
     * @property messageCount The number of messages on the server, or `null` if it isn't known yet.
     */
    data class Folder(
        val id: FolderId,
        val name: String,
        val isSelected: Boolean,
        val messageCount: Int? = null,
        val estimatedBytes: Long = 0,
    )

    sealed interface Event {
        data class OnFolderClick(val id: FolderId) : Event
        data class OnMeteredNetworkChange(val isAllowed: Boolean) : Event
        data object OnStartClick : Event
        data object OnPauseClick : Event
        data object OnResumeClick : Event
        data object OnCancelClick : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data object NavigateBack : Effect
    }
}
