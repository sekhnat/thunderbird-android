package net.thunderbird.feature.mail.download.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadScheduler

internal class FakeMailDownloadScheduler : MailDownloadScheduler {
    val events = mutableListOf<String>()

    override fun schedule(accountId: AccountId, isMeteredNetworkAllowed: Boolean) {
        events += "schedule $isMeteredNetworkAllowed"
    }

    override fun cancel(accountId: AccountId) {
        events += "cancel"
    }
}
