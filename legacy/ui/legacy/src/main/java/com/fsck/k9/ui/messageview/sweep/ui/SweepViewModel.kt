package com.fsck.k9.ui.messageview.sweep.ui

import androidx.lifecycle.viewModelScope
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.controller.MessageRemoval
import com.fsck.k9.controller.MessageSweeper
import com.fsck.k9.controller.SweepRange
import com.fsck.k9.controller.SweepableMessage
import com.fsck.k9.controller.SweepableMessages
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Destination
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Effect
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Event
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.State
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Sweep
import kotlin.time.Clock
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel

internal class SweepViewModel(
    private val messageSweeper: MessageSweeper,
    private val clock: Clock,
) : BaseViewModel<State, Event, Effect>(initialState = State()), SweepContract.ViewModel {
    private var displayedMessage: MessageReference? = null
    private var sweepable: SweepableMessages? = null

    override fun event(event: Event) {
        when (event) {
            is Event.OnSweepClick -> load(event.message, event.senderAddress)
            is Event.OnRangeClick -> updateSweep { it.copy(range = event.range) }
            Event.OnDeleteClick -> changeDestination(null)
            Event.OnChooseFolderClick -> displayedMessage?.let { emitEffect(Effect.ChooseFolder(it)) }
            is Event.OnFolderChosen -> changeDestination(event.destination)
            Event.OnConfirmClick -> confirm()
            Event.OnDismiss -> updateState { State() }
        }
    }

    private fun load(message: MessageReference, senderAddress: String) {
        viewModelScope.launch {
            val sweepable = messageSweeper.findMessages(message.accountId, message.folderId, senderAddress)
            displayedMessage = message
            this@SweepViewModel.sweepable = sweepable

            updateState {
                State(
                    Sweep(
                        senderAddress = senderAddress,
                        messageCounts = countMessages(destination = null),
                        range = SweepRange.ALL,
                        destination = null,
                        isMovable = sweepable.isMovable,
                        isDeletedPermanently = sweepable.isDeletedPermanently,
                    ),
                )
            }
        }
    }

    private fun changeDestination(destination: Destination?) {
        updateSweep { it.copy(destination = destination, messageCounts = countMessages(destination)) }
    }

    private fun countMessages(destination: Destination?) = SweepRange.entries
        .associateWith { selectMessages(it, destination).size }
        .toImmutableMap()

    private fun selectMessages(range: SweepRange, destination: Destination?): List<SweepableMessage> {
        val messages = range.select(sweepable?.messages.orEmpty(), now = clock.now())
        return if (destination == null) messages else messages.filter { it.isMovable }
    }

    private fun confirm() {
        val sweep = state.value.sweep ?: return
        val messages = selectMessages(sweep.range, sweep.destination).map { it.reference }
        updateState { State() }
        if (messages.isEmpty()) return

        val removal = if (sweep.destination == null) {
            MessageRemoval.Delete(messages, isThreads = false)
        } else {
            val destinationFolderIds = mapOf(messages.first().accountId to sweep.destination.folderId)
            MessageRemoval.Move(messages, isThreads = false, destinationFolderIds)
        }
        emitEffect(Effect.Remove(removal, isDisplayedMessageRemoved = displayedMessage in messages))
    }

    private fun updateSweep(updater: (Sweep) -> Sweep) {
        updateState { state -> state.copy(sweep = state.sweep?.let(updater)) }
    }
}
