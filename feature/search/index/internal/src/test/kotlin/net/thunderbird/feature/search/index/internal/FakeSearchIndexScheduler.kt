package net.thunderbird.feature.search.index.internal

import net.thunderbird.feature.search.index.SearchIndexScheduler

internal class FakeSearchIndexScheduler : SearchIndexScheduler {
    var isScheduled = false
        private set

    override fun schedule() {
        isScheduled = true
    }

    override fun cancel() {
        isScheduled = false
    }
}
