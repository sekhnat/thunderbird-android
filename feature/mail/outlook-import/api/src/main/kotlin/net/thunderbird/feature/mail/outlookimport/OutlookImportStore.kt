package net.thunderbird.feature.mail.outlookimport

import net.thunderbird.feature.account.AccountId

/**
 * Remembers an import when the app is closed. The data is removed together with the account.
 */
interface OutlookImportStore {
    fun load(accountId: AccountId): String?

    fun save(accountId: AccountId, outlookImport: String?)
}
