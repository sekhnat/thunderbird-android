package net.thunderbird.feature.search.index.internal.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.search.index.SearchIndexManager
import net.thunderbird.feature.search.index.SearchIndexProgressBanner
import net.thunderbird.feature.search.index.internal.R

internal class DefaultSearchIndexProgressBanner(private val manager: SearchIndexManager) : SearchIndexProgressBanner {
    @Composable
    override fun Content(modifier: Modifier) {
        val index by remember { manager.observe() }.collectAsStateWithLifecycle(initialValue = null)
        val progress = index?.takeIf { it.missingCount > 0 }?.progress ?: return

        Surface(modifier = modifier) {
            SearchIndexProgress(
                title = stringResource(R.string.search_index_slow_search_notice),
                progress = progress,
                modifier = Modifier.padding(BoltTheme.spacings.double),
            )
        }
    }
}
