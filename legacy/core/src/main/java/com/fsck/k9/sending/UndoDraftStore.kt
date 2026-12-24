package com.fsck.k9.sending

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.MessageId

/**
 * Keeps drafts of messages in the Outbox for as long as sending them can be undone.
 */
interface UndoDraftStore {
    fun save(accountId: AccountId, messageId: MessageId, draft: UndoDraft)

    /**
     * Returns `null` if there is no draft, or if it can't be read.
     */
    fun load(accountId: AccountId, messageId: MessageId): UndoDraft?

    fun delete(accountId: AccountId, messageId: MessageId)

    /**
     * Deletes all drafts of the account except for those of the given messages.
     */
    fun deleteOthers(accountId: AccountId, messageIds: Set<MessageId>)
}
