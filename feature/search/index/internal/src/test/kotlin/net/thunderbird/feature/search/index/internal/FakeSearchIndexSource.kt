package net.thunderbird.feature.search.index.internal

import java.io.IOException
import kotlinx.coroutines.runBlocking
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.search.index.SearchIndexSource

internal class FakeSearchIndexSource(vararg accounts: Pair<AccountId, FakeAccount>) : SearchIndexSource {
    private val accounts = accounts.toMap().toMutableMap()

    /** Called before each batch. */
    var onIndexMessages: suspend () -> Unit = {}
    val failingAccounts = mutableSetOf<AccountId>()

    override fun getAccountIds(): List<AccountId> = accounts.keys.toList()

    override fun getCounts(accountId: AccountId): SearchIndexSource.Counts = getAccount(accountId).let {
        SearchIndexSource.Counts(it.messageCount, it.missingCount, it.queuedCount, it.queueTotal)
    }

    override fun queueAllMessages(accountId: AccountId) {
        getAccount(accountId).apply {
            queuedCount = messageCount
            queueTotal = messageCount
        }
    }

    override fun clearQueue(accountId: AccountId) {
        getAccount(accountId).apply { queuedCount = missingCount }
    }

    override fun indexNextMessages(accountId: AccountId, limit: Int): SearchIndexSource.IndexedMessages {
        runBlocking { onIndexMessages() }
        val account = getAccount(accountId)
        val count = account.queuedCount.coerceAtMost(limit)
        val missingCount = account.missingCount.coerceAtMost(count)
        account.queuedCount -= count
        account.missingCount -= missingCount
        return SearchIndexSource.IndexedMessages(count, missingCount)
    }

    override fun isCanceled(accountId: AccountId): Boolean = getAccount(accountId).isCanceled

    override fun setCanceled(accountId: AccountId, isCanceled: Boolean) {
        getAccount(accountId).isCanceled = isCanceled
    }

    fun removeAccount(accountId: AccountId) {
        accounts.remove(accountId)
    }

    private fun getAccount(accountId: AccountId): FakeAccount {
        if (accountId in failingAccounts) throw IOException("Test")
        return accounts.getValue(accountId)
    }
}

internal class FakeAccount(
    var messageCount: Int,
    var missingCount: Int = 0,
    var queuedCount: Int = missingCount,
    var queueTotal: Int = missingCount,
    var isCanceled: Boolean = false,
)
