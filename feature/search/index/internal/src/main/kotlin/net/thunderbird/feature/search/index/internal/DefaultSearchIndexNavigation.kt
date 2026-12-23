package net.thunderbird.feature.search.index.internal

import androidx.navigation.NavGraphBuilder
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.search.index.SearchIndexNavigation
import net.thunderbird.feature.search.index.SearchIndexRoute
import net.thunderbird.feature.search.index.internal.ui.SearchIndexScreen

internal class DefaultSearchIndexNavigation : SearchIndexNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (SearchIndexRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<SearchIndexRoute>(basePath = SearchIndexRoute.BASE_PATH) {
                SearchIndexScreen(onBack = onBack)
            }
        }
    }
}
