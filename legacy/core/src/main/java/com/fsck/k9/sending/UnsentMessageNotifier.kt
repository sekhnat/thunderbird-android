package com.fsck.k9.sending

/**
 * Lets the user undo sending while the app isn't on the screen.
 */
interface UnsentMessageNotifier {
    /**
     * Shows a notification for each of the messages, and removes all others.
     */
    fun update(messages: List<UnsentMessage>)
}
