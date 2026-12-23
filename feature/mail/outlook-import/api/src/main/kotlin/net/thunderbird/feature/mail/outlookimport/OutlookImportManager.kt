package net.thunderbird.feature.mail.outlookimport

import kotlinx.coroutines.flow.Flow
import net.thunderbird.feature.account.AccountId

/**
 * Imports emails from Outlook data files in the background. There is at most one import for each account.
 */
interface OutlookImportManager {
    /**
     * Emits the import of an account whenever it changes, or `null` if there is none.
     */
    fun observe(accountId: AccountId): Flow<OutlookImport?>

    suspend fun start(accountId: AccountId, outlookImport: OutlookImport)

    suspend fun pause(accountId: AccountId)

    /**
     * Continues an import that was paused or stopped.
     */
    suspend fun resume(accountId: AccountId)

    /**
     * Stops the import and forgets about it. Messages that were imported are kept.
     */
    suspend fun cancel(accountId: AccountId)

    /**
     * Performs the import. This must only be called by the background job started by [OutlookImportScheduler].
     *
     * @return `false` if the job should be run again later.
     */
    suspend fun run(accountId: AccountId): Boolean
}
