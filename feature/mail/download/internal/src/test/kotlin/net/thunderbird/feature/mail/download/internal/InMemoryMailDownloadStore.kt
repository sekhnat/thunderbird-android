package net.thunderbird.feature.mail.download.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadStore

internal class InMemoryMailDownloadStore : MailDownloadStore {
    private val downloads = mutableMapOf<AccountId, String?>()

    override fun load(accountId: AccountId): String? = downloads[accountId]

    override fun save(accountId: AccountId, download: String?) {
        downloads[accountId] = download
    }
}
