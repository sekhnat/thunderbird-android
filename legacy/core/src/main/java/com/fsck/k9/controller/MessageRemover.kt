package com.fsck.k9.controller

/**
 * Does the work for [UndoableMessageRemover].
 */
interface MessageRemover {
    /**
     * Returns the part of the removal that can be carried out, or `null` if there is nothing to do.
     */
    fun findRemovable(removal: MessageRemoval): MessageRemoval?

    /**
     * Whether it is safe to wait before carrying out the removal.
     */
    fun canWait(removal: MessageRemoval): Boolean

    /**
     * Hides the messages from message lists without changing them.
     */
    fun hide(removal: MessageRemoval)

    /**
     * Makes hidden messages visible again.
     */
    fun show(removal: MessageRemoval)

    /**
     * Carries out the removal, on the device and on the server.
     */
    fun remove(removal: MessageRemoval)
}
