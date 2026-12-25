package net.thunderbird.feature.mail.outlookexport

import kotlinx.coroutines.flow.Flow
import net.thunderbird.feature.account.AccountId

/**
 * Exports emails to Outlook data files in the background. There is at most one export for each account.
 */
interface OutlookExportManager {
    /**
     * Emits the export of an account whenever it changes, or `null` if there is none.
     */
    fun observe(accountId: AccountId): Flow<OutlookExport?>

    suspend fun start(accountId: AccountId, outlookExport: OutlookExport)

    /**
     * Stops the export and forgets about it. The file is deleted unless it is complete.
     */
    suspend fun cancel(accountId: AccountId)

    /**
     * Performs the export. This must only be called by the background job started by [OutlookExportScheduler].
     *
     * @return `false` if the job should be run again later.
     */
    suspend fun run(accountId: AccountId): Boolean
}
