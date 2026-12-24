package net.thunderbird.app.common.feature.search.saved

import net.thunderbird.feature.search.legacy.saved.SavedSearchRepository
import org.koin.dsl.module

internal val savedSearchDiModule = module {
    single<SavedSearchRepository> {
        DefaultSavedSearchRepository(
            storageProvider = get(),
            preferenceChangeBroker = get(),
            logger = get(),
        )
    }
}
