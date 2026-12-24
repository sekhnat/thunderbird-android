package com.fsck.k9.sending

import kotlin.time.Duration
import net.thunderbird.feature.account.AccountId

/**
 * Makes sure that messages are sent even if the app was closed in the meantime.
 */
interface SendScheduler {
    /**
     * Calls [MessageSender.sendWaitingMessages] after the given time, as soon as there is a connection. Replaces what
     * was scheduled before.
     */
    fun schedule(accountId: AccountId, delay: Duration)
}
