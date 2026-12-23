package net.thunderbird.feature.search.index

import kotlinx.coroutines.flow.Flow

/**
 * Adds the messages of all accounts to the search index in the background.
 *
 * New messages are added right away when they are saved. So this is only necessary after the format of the index was
 * changed, or if the user asks for it.
 */
interface SearchIndexManager {
    fun observe(): Flow<SearchIndex>

    /**
     * Continues to index messages if that isn't finished, unless the user canceled it.
     */
    suspend fun startIfNecessary()

    /**
     * Indexes all messages again. Does nothing if messages are being indexed already.
     */
    suspend fun rebuild()

    /**
     * Stops to index messages. The messages can still be found, but it takes longer if they aren't in the index yet.
     */
    suspend fun cancel()

    /**
     * Indexes the messages. This must only be called by the background job started by [SearchIndexScheduler].
     *
     * @return `false` if the job should be run again later.
     */
    suspend fun run(): Boolean
}
