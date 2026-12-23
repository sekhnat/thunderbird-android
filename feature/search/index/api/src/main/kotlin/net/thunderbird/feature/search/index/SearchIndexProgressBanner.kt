package net.thunderbird.feature.search.index

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Tells the user that searching takes longer until all messages are in the search index. Displays nothing after that.
 */
interface SearchIndexProgressBanner {
    @Composable
    fun Content(modifier: Modifier)
}
