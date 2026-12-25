package net.thunderbird.app.common.feature.mail.outlookexport

import app.k9mail.legacy.mailstore.MessageStoreManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookexport.OutlookExportStore

private const val EXTRA_OUTLOOK_IMPORT = "outlookExport"

/**
 * Saves the state of the export in the message database of the account.
 */
internal class LegacyOutlookExportStore(private val messageStoreManager: MessageStoreManager) : OutlookExportStore {
    override fun load(accountId: AccountId): String? {
        return messageStoreManager.getMessageStore(accountId).getExtraString(EXTRA_OUTLOOK_IMPORT)?.ifEmpty { null }
    }

    override fun save(accountId: AccountId, outlookExport: String?) {
        messageStoreManager.getMessageStore(accountId).setExtraString(EXTRA_OUTLOOK_IMPORT, outlookExport.orEmpty())
    }
}
