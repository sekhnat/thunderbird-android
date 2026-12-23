package app.k9mail.legacy.mailstore

/**
 * @property messageCount The number of messages that can be found by a search.
 * @property missingCount The number of messages that aren't in the search index yet. Finding them takes longer.
 * @property queuedCount The number of messages that still have to be indexed, because they are missing or because the
 *   user wants to index everything again.
 * @property queueTotal The number of messages that had to be indexed at the beginning.
 */
data class SearchIndexState(
    val messageCount: Int,
    val missingCount: Int,
    val queuedCount: Int,
    val queueTotal: Int,
)
