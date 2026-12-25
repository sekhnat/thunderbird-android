package net.thunderbird.feature.mail.outlookexport.internal.ui

import androidx.compose.runtime.Stable
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportableFolder

/** Outlook doesn't open larger files with its default settings. */
private const val OUTLOOK_MAX_SIZE = 50L * 1024 * 1024 * 1024

internal interface OutlookExportContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    sealed interface State {
        data object Loading : State

        /**
         * The user selects the folders to export.
         *
         * @property isCompletingMessages Whether missing parts of messages are downloaded before the export.
         */
        @Stable
        data class Selection(
            val folders: ImmutableList<Folder>,
            val isCompletingMessages: Boolean = true,
        ) : State {
            private val selectedFolders get() = folders.filter { it.isSelected }.map { it.folder }
            val canStart: Boolean get() = selectedFolders.isNotEmpty()
            val messageCount: Int get() = selectedFolders.sumOf { it.messageCount }
            val incompleteCount: Int get() = selectedFolders.sumOf { it.incompleteCount }
            val estimatedBytes: Long get() = selectedFolders.sumOf { it.estimatedBytes }
            val isTooLargeForOutlook: Boolean get() = estimatedBytes > OUTLOOK_MAX_SIZE
        }

        @Stable
        data class Progress(val outlookExport: OutlookExport) : State
    }

    data class Folder(val folder: ExportableFolder, val isSelected: Boolean)

    sealed interface Event {
        /** The number of messages can change while the user is on another screen. */
        data object OnResume : Event
        data class OnFolderClick(val id: FolderId) : Event
        data class OnCompleteMessagesChange(val isCompletingMessages: Boolean) : Event
        data object OnStartClick : Event
        data class OnFileChosen(val uri: String) : Event
        data object OnCancelClick : Event
    }

    sealed interface Effect {
        data class ChooseFile(val suggestedName: String) : Effect
    }
}
