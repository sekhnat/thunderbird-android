package net.thunderbird.feature.mail.addresslist.internal

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.AddressSource
import net.thunderbird.feature.mail.addresslist.KnownAddress

private const val BATCH_SIZE = 500
private val COMPLETE_UPDATE_INTERVAL = 1.days
private val WHITESPACE_REGEX = Regex("\\s+")

@Suppress("TooManyFunctions")
internal class DefaultAddressList(
    private val database: AddressDatabase,
    private val source: AddressSource,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AddressList {
    private val mutex = Mutex()
    private val currentState = MutableStateFlow<AddressListState?>(null)

    override val state: Flow<AddressListState> = currentState
        .onStart { if (currentState.value == null) refreshState() }
        .filterNotNull()
        .flowOn(ioDispatcher)

    override suspend fun getAddresses(query: String, includeAutomated: Boolean): List<KnownAddress> {
        return withContext(ioDispatcher) {
            if (database.isEnabled) {
                database.search(
                    query.toTerms(),
                    maxResults = null,
                    includeAutomated,
                )
            } else {
                emptyList()
            }
        }
    }

    private fun String.toTerms() = toSearchText().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }

    override suspend fun remove(address: String) = changeDatabase { database.remove(address) }

    override fun search(query: String, maxResults: Int): List<KnownAddress> {
        val terms = query.toTerms()
        return if (terms.isEmpty() || !database.isEnabled) emptyList() else database.search(terms, maxResults)
    }

    override suspend fun setEnabled(isEnabled: Boolean) {
        changeDatabase { database.isEnabled = isEnabled }
        if (isEnabled) updateAll()
    }

    override suspend fun clear() = changeDatabase {
        database.clear()
        database.restoreRemovedAddresses()
        database.clearedAt = clock.now().toEpochMilliseconds()
    }

    override suspend fun rebuild() {
        changeDatabase {
            database.clear()
            database.clearedAt = 0
        }
        updateAll()
    }

    override suspend fun updateAll() {
        withContext(ioDispatcher) { source.getAccountIds() }.forEach { update(it) }
    }

    override suspend fun update(accountId: AccountId, isComplete: Boolean) = changeDatabase {
        if (!database.isEnabled) return@changeDatabase

        val now = clock.now().toEpochMilliseconds()
        val timeSinceCompleteUpdate = now - database.getLastCompleteUpdate(accountId)
        val isCompleteUpdate = isComplete || timeSinceCompleteUpdate !in 0..COMPLETE_UPDATE_INTERVAL.inWholeMilliseconds
        currentState.update { it?.copy(isUpdating = true) }
        collectAddresses(accountId, completeUpdateTime = now.takeIf { isCompleteUpdate })
    }

    override suspend fun removeAccount(accountId: AccountId) = changeDatabase { database.removeAccount(accountId) }

    private suspend fun collectAddresses(accountId: AccountId, completeUpdateTime: Long?) {
        val collector = AddressCollector(source.getOwnAddresses())
        val clearedAt = database.clearedAt
        val firstMessageId = if (completeUpdateTime == null) database.getLastMessageId(accountId) else 0L

        var lastMessageId = firstMessageId
        do {
            currentCoroutineContext().ensureActive()
            val messages = source.readMessages(accountId, afterMessageId = lastMessageId, maxCount = BATCH_SIZE)
            messages.filter { it.date > clearedAt }.forEach { collector.add(it) }
            lastMessageId = messages.lastOrNull()?.messageId ?: lastMessageId
        } while (messages.size == BATCH_SIZE)

        if (completeUpdateTime != null || lastMessageId != firstMessageId) {
            database.save(accountId, collector.result, lastMessageId, completeUpdateTime)
        }
    }

    private suspend fun changeDatabase(block: suspend () -> Unit) = withContext(ioDispatcher) {
        mutex.withLock {
            try {
                block()
            } finally {
                refreshState()
            }
        }
    }

    private fun refreshState() {
        currentState.value = AddressListState(database.isEnabled, database.countAddresses())
    }
}
