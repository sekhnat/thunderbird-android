package net.thunderbird.app.common.feature.mail.outlookimport

import app.k9mail.legacy.mailstore.MessageStoreManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.OutlookImportStore

private const val EXTRA_OUTLOOK_IMPORT = "outlookImport"

/**
 * Saves the state of the import in the message database of the account.
 */
internal class LegacyOutlookImportStore(private val messageStoreManager: MessageStoreManager) : OutlookImportStore {
    override fun load(accountId: AccountId): String? {
        return messageStoreManager.getMessageStore(accountId).getExtraString(EXTRA_OUTLOOK_IMPORT)?.ifEmpty { null }
    }

    override fun save(accountId: AccountId, outlookImport: String?) {
        messageStoreManager.getMessageStore(accountId).setExtraString(EXTRA_OUTLOOK_IMPORT, outlookImport.orEmpty())
    }
}
