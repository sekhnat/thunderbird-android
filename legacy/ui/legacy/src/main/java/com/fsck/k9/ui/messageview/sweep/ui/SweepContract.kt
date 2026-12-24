package com.fsck.k9.ui.messageview.sweep.ui

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.controller.MessageRemoval
import com.fsck.k9.controller.SweepRange
import kotlinx.collections.immutable.ImmutableMap
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.folder.FolderId

internal interface SweepContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property sweep Is `null` while nothing is shown.
     */
    data class State(val sweep: Sweep? = null)

    /**
     * @property messageCounts The number of messages that each range would remove.
     * @property destination The folder to move the messages to, or `null` to delete them.
     */
    data class Sweep(
        val senderAddress: String,
        val messageCounts: ImmutableMap<SweepRange, Int>,
        val range: SweepRange,
        val destination: Destination?,
        val isMovable: Boolean,
        val isDeletedPermanently: Boolean,
    ) {
        val messageCount: Int
            get() = messageCounts[range] ?: 0
    }

    data class Destination(val folderId: FolderId, val name: String)

    sealed interface Event {
        /**
         * @property message The message that is displayed. Its folder is swept.
         */
        data class OnSweepClick(val message: MessageReference, val senderAddress: String) : Event
        data class OnRangeClick(val range: SweepRange) : Event
        data object OnDeleteClick : Event
        data object OnChooseFolderClick : Event
        data class OnFolderChosen(val destination: Destination) : Event
        data object OnConfirmClick : Event
        data object OnDismiss : Event
    }

    sealed interface Effect {
        data class ChooseFolder(val message: MessageReference) : Effect

        /**
         * @property isDisplayedMessageRemoved Whether the message that is displayed is one of the removed messages.
         */
        data class Remove(val removal: MessageRemoval, val isDisplayedMessageRemoved: Boolean) : Effect
    }
}
