package net.thunderbird.feature.mail.download

import net.thunderbird.feature.account.AccountId

/**
 * Downloads the missing content of messages that were only downloaded partially by a regular sync, e.g. attachments.
 */
interface MessageCompleter {
    /**
     * Whether there is something to download.
     */
    suspend fun isNeeded(accountId: AccountId): Boolean

    /**
     * Performs the download, starting with the newest message. This must only be called by a background job.
     */
    suspend fun run(accountId: AccountId): Result

    enum class Result {
        /** There is nothing left to do for now. */
        DONE,

        /** The time for one run is over. The job should be run again. */
        UNFINISHED,

        /** There is no connection. The job should be run again later. */
        CONNECTION_FAILED,
    }
}
