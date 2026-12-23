package net.thunderbird.feature.search.index

/**
 * Runs [SearchIndexManager.run] in the background.
 */
interface SearchIndexScheduler {
    /**
     * Does nothing if the job is already running or waiting.
     */
    fun schedule()

    fun cancel()
}
