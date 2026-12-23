package net.thunderbird.app.common.feature.mail.download

import app.k9mail.legacy.mailstore.MessageStoreManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MessageCompletionStore

private const val EXTRA_COMPLETION_ATTEMPTS = "messageCompletionAttempts"

/**
 * Saves unsuccessful attempts in the message database of the account.
 */
internal class LegacyMessageCompletionStore(
    private val messageStoreManager: MessageStoreManager,
) : MessageCompletionStore {
    override fun load(accountId: AccountId): String? {
        return messageStoreManager.getMessageStore(accountId).getExtraString(EXTRA_COMPLETION_ATTEMPTS)?.ifEmpty {
            null
        }
    }

    override fun save(accountId: AccountId, attempts: String?) {
        messageStoreManager.getMessageStore(accountId).setExtraString(EXTRA_COMPLETION_ATTEMPTS, attempts.orEmpty())
    }
}
