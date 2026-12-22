package net.thunderbird.feature.mail.download

import net.thunderbird.feature.account.AccountId

/**
 * Runs [MailDownloadManager.run] in the background.
 */
interface MailDownloadScheduler {
    fun schedule(accountId: AccountId, isMeteredNetworkAllowed: Boolean)

    fun cancel(accountId: AccountId)
}
