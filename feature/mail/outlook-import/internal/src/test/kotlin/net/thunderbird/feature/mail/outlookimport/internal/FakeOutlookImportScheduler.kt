package net.thunderbird.feature.mail.outlookimport.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.OutlookImportScheduler

internal class FakeOutlookImportScheduler : OutlookImportScheduler {
    val events = mutableListOf<String>()

    override fun schedule(accountId: AccountId) {
        events += "schedule"
    }

    override fun cancel(accountId: AccountId) {
        events += "cancel"
    }
}
