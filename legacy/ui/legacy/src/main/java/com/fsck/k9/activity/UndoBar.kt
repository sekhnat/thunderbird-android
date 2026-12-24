package com.fsck.k9.activity

import android.app.Activity
import android.text.format.DateFormat
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fsck.k9.controller.MessageRemoval
import com.fsck.k9.controller.UndoableMessageRemover
import com.fsck.k9.sending.MessageSender
import com.fsck.k9.sending.UnsentMessage
import com.fsck.k9.ui.R
import com.google.android.material.snackbar.Snackbar
import java.util.Date
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.launch

/**
 * Offers to undo the last removal of messages, or to undo sending a message, for as long as that is possible.
 *
 * @param findHostView Returns a view of the part of the screen that is currently displayed.
 */
internal class UndoBar(
    private val activity: ComponentActivity,
    private val undoableMessageRemover: UndoableMessageRemover,
    private val messageSender: MessageSender,
    private val findHostView: () -> View?,
) {
    private var item: Item? = null
    private var snackbar: Snackbar? = null

    fun init() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { showSendingInBar() }
                observeLatestItem().collect(::update)
            }
        }
    }

    private suspend fun showSendingInBar() {
        messageSender.setBarVisible(true)
        try {
            awaitCancellation()
        } finally {
            messageSender.setBarVisible(false)
        }
    }

    private fun observeLatestItem(): Flow<Item?> {
        val removals = undoableMessageRemover.pendingRemoval
        val sendings = messageSender.barMessage
        return combine(removals, sendings) { removal, message ->
            listOfNotNull(removal?.let { Item.Removal(it) }, message?.let { Item.Sending(it) })
        }.observeLatest()
    }

    /**
     * Call this when another part of the screen is displayed.
     */
    fun onHostViewChanged() {
        if (snackbar?.isShownOrQueued == true) update(item)
    }

    private fun update(newItem: Item?) {
        snackbar?.dismiss()
        snackbar = null
        item = newItem

        if (newItem == null) return
        val hostView = findHostView() ?: return
        snackbar = Snackbar.make(hostView, newItem.getText(activity), Snackbar.LENGTH_INDEFINITE)
            .setAction(R.string.undo_action) { undo(newItem) }
            .apply { show() }
    }

    private fun undo(item: Item) {
        when (item) {
            is Item.Removal -> undoableMessageRemover.undo(item.removal)

            is Item.Sending -> {
                val message = item.message
                activity.startActivity(
                    UndoSendActivity.createIntent(activity, message.accountId, message.messageId),
                )
            }
        }
    }

    sealed interface Item {
        data class Removal(val removal: UndoableMessageRemover.PendingRemoval) : Item
        data class Sending(val message: UnsentMessage) : Item
    }
}

/**
 * Emits the item that was added last and is still there.
 */
internal fun <T : Any> Flow<List<T>>.observeLatest(): Flow<T?> {
    return scan(Pair(emptyList<T>(), null as T?)) { (previousItems, previousLatest), items ->
        val latest = items.firstOrNull { it !in previousItems }
            ?: previousLatest.takeIf { it in items }
            ?: items.firstOrNull()
        items to latest
    }.map { (_, latest) -> latest }.distinctUntilChanged()
}

private fun UndoBar.Item.getText(activity: Activity): String = when (this) {
    is UndoBar.Item.Removal -> activity.getString(removal.removal.getText())

    is UndoBar.Item.Sending if message.waitingTime >= 1.minutes -> {
        val time = DateFormat.getTimeFormat(activity).format(Date(message.sendAt.toEpochMilliseconds()))
        activity.getString(R.string.undo_bar_sending_at, time)
    }

    is UndoBar.Item.Sending -> {
        val seconds = message.waitingTime.inWholeSeconds.toInt()
        activity.resources.getQuantityString(R.plurals.undo_bar_sending_in_seconds, seconds, seconds)
    }
}

@StringRes
internal fun MessageRemoval.getText(): Int = when (this) {
    is MessageRemoval.Delete -> R.string.undo_bar_deleted
    is MessageRemoval.Archive -> R.string.undo_bar_archived
    is MessageRemoval.Move if isSpam -> R.string.undo_bar_moved_to_spam
    is MessageRemoval.Move -> R.string.undo_bar_moved
}
