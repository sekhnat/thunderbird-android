package net.thunderbird.feature.mail.outlookexport

import net.thunderbird.feature.account.AccountId

/**
 * Runs [OutlookExportManager.run] in the background.
 */
interface OutlookExportScheduler {
    fun schedule(accountId: AccountId)

    fun cancel(accountId: AccountId)
}
