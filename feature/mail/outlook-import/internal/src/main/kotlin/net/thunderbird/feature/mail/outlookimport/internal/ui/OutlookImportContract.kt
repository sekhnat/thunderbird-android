package net.thunderbird.feature.mail.outlookimport.internal.ui

import androidx.compose.runtime.Stable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.outlookimport.ImportedFile
import net.thunderbird.feature.mail.outlookimport.OutlookImport

internal interface OutlookImportContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    sealed interface State {
        data object Loading : State

        /**
         * The user chooses a file, or removes messages that were imported earlier.
         *
         * @property fileToRemove The file whose messages are removed if the user confirms it.
         */
        @Stable
        data class Start(
            val importedFiles: ImmutableList<ImportedFile> = persistentListOf(),
            val fileToRemove: ImportedFile? = null,
            val error: Error? = null,
        ) : State

        /**
         * The user selects the folders to import.
         *
         * @property freeBytes The storage space that can be used for messages.
         */
        @Stable
        data class Selection(
            val fileUri: String,
            val fileId: String,
            val fileName: String,
            val folders: ImmutableList<Folder>,
            val freeBytes: Long,
            val damagedFolderCount: Int = 0,
        ) : State {
            private val selectedFolders get() = folders.filter { it.isSelected }
            val canStart: Boolean get() = selectedFolders.isNotEmpty()
            val messageCount: Int get() = selectedFolders.sumOf { it.messageCount }
            val estimatedBytes: Long get() = selectedFolders.sumOf { it.estimatedBytes }
            val isSpaceLow: Boolean get() = estimatedBytes > freeBytes
        }

        @Stable
        data class Progress(val outlookImport: OutlookImport) : State
    }

    data class Folder(
        val id: Int,
        val path: List<String>,
        val messageCount: Int,
        val estimatedBytes: Long,
        val isSelected: Boolean,
    )

    enum class Error {
        INVALID_FILE,
        UNSUPPORTED_FILE,
        FILE_UNAVAILABLE,
        FILE_NOT_ON_DEVICE,
        NO_MESSAGES,
    }

    sealed interface Event {
        data object OnChooseFileClick : Event
        data class OnFileChosen(val uri: String) : Event
        data class OnFolderClick(val id: Int) : Event
        data object OnStartClick : Event
        data object OnPauseClick : Event
        data object OnResumeClick : Event
        data object OnCancelClick : Event
        data class OnRemoveClick(val file: ImportedFile) : Event
        data object OnRemoveConfirmed : Event
        data object OnRemoveDismissed : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data object ChooseFile : Effect
        data object NavigateBack : Effect
    }
}
