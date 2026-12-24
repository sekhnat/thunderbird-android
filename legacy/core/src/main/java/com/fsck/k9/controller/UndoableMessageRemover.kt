package com.fsck.k9.controller

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch

private val UNDO_TIME = 5.seconds

/**
 * Hides messages right away, but waits a moment before they are really deleted or moved, so the user can undo it.
 *
 * Only one removal waits at a time. If the app is closed before the time is up, the messages stay where they are.
 */
class UndoableMessageRemover(
    private val messageRemover: MessageRemover,
    private val coroutineScope: CoroutineScope,
    private val undoTime: Duration = UNDO_TIME,
) {
    private val _pendingRemoval = MutableStateFlow<PendingRemoval?>(null)

    /**
     * The removal that can be undone, or `null` if there is none.
     */
    val pendingRemoval: StateFlow<PendingRemoval?> = _pendingRemoval.asStateFlow()

    /**
     * Carries out the previous removal and starts to wait for this one.
     */
    fun remove(requestedRemoval: MessageRemoval) {
        val removal = messageRemover.findRemovable(requestedRemoval) ?: return
        if (!messageRemover.canWait(removal)) {
            finishPending()
            messageRemover.remove(removal)
            return
        }

        messageRemover.hide(removal)
        val pending = PendingRemoval(removal)
        val previous = _pendingRemoval.getAndUpdate { pending }

        coroutineScope.launch {
            previous?.let { messageRemover.remove(it.removal) }
        }
        coroutineScope.launch {
            delay(undoTime)
            finish(pending)
        }
    }

    /**
     * Does nothing if it is too late.
     */
    fun undo(pending: PendingRemoval) {
        if (_pendingRemoval.compareAndSet(pending, null)) {
            messageRemover.show(pending.removal)
        }
    }

    /**
     * Carries out the waiting removal now. Use this before actions that depend on the result.
     */
    fun finishPending() {
        _pendingRemoval.value?.let { finish(it) }
    }

    private fun finish(pending: PendingRemoval) {
        if (_pendingRemoval.compareAndSet(pending, null)) {
            messageRemover.remove(pending.removal)
        }
    }

    /**
     * Deliberately not a data class. The same messages can be removed again after an undo.
     */
    class PendingRemoval internal constructor(val removal: MessageRemoval)
}
