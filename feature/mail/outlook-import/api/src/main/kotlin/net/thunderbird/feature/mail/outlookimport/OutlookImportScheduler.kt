package net.thunderbird.feature.mail.outlookimport

import net.thunderbird.feature.account.AccountId

/**
 * Runs [OutlookImportManager.run] in the background.
 */
interface OutlookImportScheduler {
    fun schedule(accountId: AccountId)

    fun cancel(accountId: AccountId)
}
