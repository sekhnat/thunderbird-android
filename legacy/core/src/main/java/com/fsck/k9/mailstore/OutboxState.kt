package com.fsck.k9.mailstore

/**
 * @property isWaiting Whether it is too early to send the message.
 */
data class OutboxState(
    val sendState: SendState,
    val numberOfSendAttempts: Int,
    val sendError: String?,
    val sendErrorTimestamp: Long,
    val isWaiting: Boolean = false,
)
