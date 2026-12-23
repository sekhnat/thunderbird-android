package net.thunderbird.feature.search.index

import net.thunderbird.feature.account.AccountId

/**
 * Gives access to the messages of the accounts and their search index.
 */
interface SearchIndexSource {
    fun getAccountIds(): List<AccountId>

    fun getCounts(accountId: AccountId): Counts

    /**
     * Request to index all messages of an account again.
     */
    fun queueAllMessages(accountId: AccountId)

    /**
     * Withdraw the request of [queueAllMessages]. Messages that aren't in the index yet stay in the queue.
     */
    fun clearQueue(accountId: AccountId)

    /**
     * Index the newest messages in the queue. The result is empty if there are none.
     */
    fun indexNextMessages(accountId: AccountId, limit: Int): IndexedMessages

    /**
     * Whether the user doesn't want the messages to be indexed now.
     */
    fun isCanceled(accountId: AccountId): Boolean

    fun setCanceled(accountId: AccountId, isCanceled: Boolean)

    /**
     * @property count The number of messages that were indexed.
     * @property missingCount The number of these messages that weren't in the index before.
     */
    data class IndexedMessages(val count: Int, val missingCount: Int)

    /**
     * @property queuedCount The number of messages that still have to be indexed.
     * @property queueTotal The number of messages that had to be indexed at the beginning.
     */
    data class Counts(
        val messageCount: Int,
        val missingCount: Int,
        val queuedCount: Int,
        val queueTotal: Int,
    )
}
