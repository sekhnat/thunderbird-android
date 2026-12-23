package net.thunderbird.feature.search.index.internal

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.search.index.SearchIndex
import net.thunderbird.feature.search.index.SearchIndexManager
import net.thunderbird.feature.search.index.SearchIndexScheduler
import net.thunderbird.feature.search.index.SearchIndexSource

private const val TAG = "SearchIndexManager"

/** Other changes to the messages have to wait while a batch is being saved. So this must not take long. */
internal const val BATCH_SIZE = 100

internal class DefaultSearchIndexManager(
    private val source: SearchIndexSource,
    private val scheduler: SearchIndexScheduler,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SearchIndexManager {
    private val accountStates = MutableStateFlow(emptyMap<AccountId, AccountState>())
    private val isRunning = MutableStateFlow(false)
    private val runMutex = Mutex()

    override fun observe(): Flow<SearchIndex> {
        return combine(accountStates, isRunning) { states, isRunning -> createSearchIndex(states.values, isRunning) }
            .onStart { updateStates() }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override suspend fun startIfNecessary() = withContext(ioDispatcher) {
        if (updateStates().any { it.isActive }) scheduler.schedule()
    }

    override suspend fun rebuild() = withContext(ioDispatcher) {
        if (updateStates().any { it.isActive }) return@withContext

        forEachAccount { accountId ->
            source.queueAllMessages(accountId)
            source.setCanceled(accountId, false)
        }
        updateStates()
        scheduler.schedule()
    }

    override suspend fun cancel() = withContext(ioDispatcher) {
        forEachAccount { accountId ->
            source.setCanceled(accountId, true)
            source.clearQueue(accountId)
        }
        scheduler.cancel()
        updateStates()
        Unit
    }

    override suspend fun run(): Boolean = withContext(ioDispatcher) {
        // The previous job might still be about to stop.
        runMutex.withLock {
            isRunning.value = true
            try {
                updateStates()
                forEachAccount { accountId -> indexMessages(accountId) }
            } finally {
                isRunning.value = false
            }
        }
    }

    private suspend fun indexMessages(accountId: AccountId) {
        while (!source.isCanceled(accountId)) {
            currentCoroutineContext().ensureActive()
            val messages = source.indexNextMessages(accountId, BATCH_SIZE)
            if (messages.count == 0) break
            subtractFromQueue(accountId, messages)
        }
        updateState(accountId)
    }

    /**
     * Counting the messages in the database after each batch would take longer than indexing them.
     */
    private fun subtractFromQueue(accountId: AccountId, messages: SearchIndexSource.IndexedMessages) {
        accountStates.update { states ->
            val state = states[accountId] ?: return@update states
            val counts = state.counts.copy(
                queuedCount = (state.counts.queuedCount - messages.count).coerceAtLeast(0),
                missingCount = (state.counts.missingCount - messages.missingCount).coerceAtLeast(0),
            )
            states + (accountId to state.copy(counts = counts))
        }
    }

    private suspend fun updateStates(): Collection<AccountState> {
        val accountIds = source.getAccountIds().toSet()
        accountStates.update { states -> states.filterKeys { it in accountIds } }
        forEachAccount { accountId -> updateState(accountId) }
        return accountStates.value.values
    }

    private fun updateState(accountId: AccountId) {
        val state = AccountState(source.getCounts(accountId), source.isCanceled(accountId))
        accountStates.update { it + (accountId to state) }
    }

    /**
     * An account can be removed at any time, or there might not be enough storage space. This must not affect the
     * other accounts.
     *
     * @return `false` if the action failed for an account.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun forEachAccount(action: suspend (AccountId) -> Unit): Boolean {
        return source.getAccountIds().map { accountId ->
            try {
                action(accountId)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, e) { "Failed to access the search index" }
                false
            }
        }.all { it }
    }

    private fun createSearchIndex(states: Collection<AccountState>, isRunning: Boolean): SearchIndex {
        val activeStates = states.filterNot { it.isCanceled }.map { it.counts }
        val progress = if (activeStates.any { it.queuedCount > 0 }) {
            SearchIndex.Progress(
                processedCount = activeStates.sumOf { it.queueTotal - it.queuedCount },
                totalCount = activeStates.sumOf { it.queueTotal },
                isRunning = isRunning,
            )
        } else {
            null
        }
        return SearchIndex(
            messageCount = states.sumOf { it.counts.messageCount },
            missingCount = states.sumOf { it.counts.missingCount },
            progress = progress,
        )
    }

    private data class AccountState(val counts: SearchIndexSource.Counts, val isCanceled: Boolean) {
        val isActive: Boolean get() = counts.queuedCount > 0 && !isCanceled
    }
}
