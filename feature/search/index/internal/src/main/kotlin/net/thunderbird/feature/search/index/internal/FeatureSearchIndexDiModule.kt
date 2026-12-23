package net.thunderbird.feature.search.index.internal

import net.thunderbird.feature.search.index.SearchIndexManager
import net.thunderbird.feature.search.index.SearchIndexNavigation
import net.thunderbird.feature.search.index.SearchIndexProgressBanner
import net.thunderbird.feature.search.index.internal.ui.DefaultSearchIndexProgressBanner
import net.thunderbird.feature.search.index.internal.ui.SearchIndexViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureSearchIndexDiModule = module {
    single<SearchIndexManager> {
        DefaultSearchIndexManager(
            source = get(),
            scheduler = get(),
            logger = get(),
        )
    }

    single<SearchIndexNavigation> { DefaultSearchIndexNavigation() }

    single<SearchIndexProgressBanner> { DefaultSearchIndexProgressBanner(manager = get()) }

    viewModel { SearchIndexViewModel(manager = get()) }
}
