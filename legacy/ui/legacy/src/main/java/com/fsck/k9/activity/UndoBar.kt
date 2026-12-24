package com.fsck.k9.activity

import android.view.View
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fsck.k9.controller.MessageRemoval
import com.fsck.k9.controller.UndoableMessageRemover
import com.fsck.k9.controller.UndoableMessageRemover.PendingRemoval
import com.fsck.k9.ui.R
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Offers to undo the last removal of messages for as long as that is possible.
 *
 * @param findHostView Returns a view of the part of the screen that is currently displayed.
 */
internal class UndoBar(
    private val lifecycleOwner: LifecycleOwner,
    private val undoableMessageRemover: UndoableMessageRemover,
    private val findHostView: () -> View?,
) {
    private var snackbar: Snackbar? = null

    fun init() {
        lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                undoableMessageRemover.pendingRemoval.collect(::update)
            }
        }
    }

    /**
     * Call this when another part of the screen is displayed.
     */
    fun onHostViewChanged() {
        if (snackbar?.isShownOrQueued == true) update(undoableMessageRemover.pendingRemoval.value)
    }

    private fun update(pendingRemoval: PendingRemoval?) {
        snackbar?.dismiss()
        snackbar = null

        if (pendingRemoval == null) return
        val hostView = findHostView() ?: return
        snackbar = Snackbar.make(hostView, pendingRemoval.removal.getText(), Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.undo_action) { undoableMessageRemover.undo(pendingRemoval) }
            .also { it.show() }
    }
}

@StringRes
internal fun MessageRemoval.getText(): Int = when (this) {
    is MessageRemoval.Delete -> R.string.undo_bar_deleted
    is MessageRemoval.Archive -> R.string.undo_bar_archived
    is MessageRemoval.Move if isSpam -> R.string.undo_bar_moved_to_spam
    is MessageRemoval.Move -> R.string.undo_bar_moved
}
