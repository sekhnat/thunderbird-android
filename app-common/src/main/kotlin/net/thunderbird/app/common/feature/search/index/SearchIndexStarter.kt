package net.thunderbird.app.common.feature.search.index

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.thunderbird.feature.search.index.SearchIndexManager

/** Starting the app is more important. */
private val START_DELAY = 5.seconds

/**
 * Indexes the messages after an app update that changed the search index, or continues that.
 */
class SearchIndexStarter(
    private val manager: SearchIndexManager,
    private val coroutineScope: CoroutineScope,
) {
    fun init() {
        coroutineScope.launch {
            delay(START_DELAY)
            manager.startIfNecessary()
        }
    }
}
