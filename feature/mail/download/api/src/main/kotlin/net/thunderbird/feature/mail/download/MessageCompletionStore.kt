package net.thunderbird.feature.mail.download

import net.thunderbird.feature.account.AccountId

/**
 * Remembers which messages couldn't be completed. The data is removed together with the account.
 */
interface MessageCompletionStore {
    fun load(accountId: AccountId): String?

    fun save(accountId: AccountId, attempts: String?)
}
