package net.thunderbird.feature.mail.outlookimport.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.OutlookImportStore

internal class InMemoryOutlookImportStore : OutlookImportStore {
    private val values = mutableMapOf<AccountId, String?>()

    override fun load(accountId: AccountId): String? = values[accountId]

    override fun save(accountId: AccountId, outlookImport: String?) {
        values[accountId] = outlookImport
    }
}
