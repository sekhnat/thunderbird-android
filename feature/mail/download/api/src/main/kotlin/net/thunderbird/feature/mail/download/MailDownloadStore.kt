package net.thunderbird.feature.mail.download

import net.thunderbird.feature.account.AccountId

/**
 * Remembers a download when the app is closed. The data is removed together with the account.
 */
interface MailDownloadStore {
    fun load(accountId: AccountId): String?

    fun save(accountId: AccountId, download: String?)
}
