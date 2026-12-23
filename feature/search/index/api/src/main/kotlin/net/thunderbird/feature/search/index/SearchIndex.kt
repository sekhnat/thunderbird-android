package net.thunderbird.feature.search.index

/**
 * How many messages of all accounts are in the search index.
 *
 * @property messageCount The number of messages that can be found by a search.
 * @property missingCount The number of messages that aren't in the index yet. They are found, but it takes longer.
 * @property progress How far the messages have been indexed, or `null` if this isn't going on.
 */
data class SearchIndex(
    val messageCount: Int,
    val missingCount: Int,
    val progress: Progress? = null,
) {
    val indexedCount: Int get() = messageCount - missingCount

    /**
     * @property isRunning Whether messages are being indexed right now. Otherwise, this is about to start.
     */
    data class Progress(
        val processedCount: Int,
        val totalCount: Int,
        val isRunning: Boolean,
    ) {
        val fraction: Float get() = if (totalCount == 0) 0f else processedCount.toFloat() / totalCount

        /** Rounded down, so that 100 % means that it is done. */
        val percentage: Int get() = if (totalCount == 0) 0 else (processedCount * PERCENT / totalCount).toInt()
    }

    private companion object {
        const val PERCENT = 100L
    }
}
