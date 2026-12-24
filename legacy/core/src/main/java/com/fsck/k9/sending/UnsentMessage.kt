package com.fsck.k9.sending

import kotlin.time.Duration
import kotlin.time.Instant
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.MessageId

/**
 * A message that waits in the Outbox, so the user can still change their mind.
 */
data class UnsentMessage(
    val accountId: AccountId,
    val messageId: MessageId,
    val subject: String?,
    val sendAt: Instant,
    val waitingTime: Duration,
) {
    /** Leaves out the subject, because it must not be logged. */
    override fun toString(): String = "UnsentMessage(messageId=$messageId, sendAt=$sendAt)"
}
