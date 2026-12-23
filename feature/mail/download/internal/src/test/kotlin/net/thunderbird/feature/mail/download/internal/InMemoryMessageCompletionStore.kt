package net.thunderbird.feature.mail.download.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MessageCompletionStore

internal class InMemoryMessageCompletionStore : MessageCompletionStore {
    val attempts = mutableMapOf<AccountId, String?>()

    override fun load(accountId: AccountId): String? = attempts[accountId]

    override fun save(accountId: AccountId, attempts: String?) {
        this.attempts[accountId] = attempts
    }
}
