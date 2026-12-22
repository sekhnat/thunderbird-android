package net.thunderbird.app.common.feature.mail.download

import app.k9mail.legacy.mailstore.MessageStoreManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadStore

private const val EXTRA_MAIL_DOWNLOAD = "mailDownload"

/**
 * Saves the state of the download in the message database of the account.
 */
internal class LegacyMailDownloadStore(private val messageStoreManager: MessageStoreManager) : MailDownloadStore {
    override fun load(accountId: AccountId): String? {
        return messageStoreManager.getMessageStore(accountId).getExtraString(EXTRA_MAIL_DOWNLOAD)?.ifEmpty { null }
    }

    override fun save(accountId: AccountId, download: String?) {
        messageStoreManager.getMessageStore(accountId).setExtraString(EXTRA_MAIL_DOWNLOAD, download.orEmpty())
    }
}
