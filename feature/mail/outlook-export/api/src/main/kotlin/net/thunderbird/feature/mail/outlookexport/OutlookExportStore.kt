package net.thunderbird.feature.mail.outlookexport

import net.thunderbird.feature.account.AccountId

/**
 * Remembers an export when the app is closed. The data is removed together with the account.
 */
interface OutlookExportStore {
    fun load(accountId: AccountId): String?

    fun save(accountId: AccountId, outlookExport: String?)
}
