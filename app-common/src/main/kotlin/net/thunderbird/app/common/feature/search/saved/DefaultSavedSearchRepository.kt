package net.thunderbird.app.common.feature.search.saved

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import net.thunderbird.app.common.core.preference.StoredList
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.preference.PreferenceChangeBroker
import net.thunderbird.core.preference.storage.StorageProvider
import net.thunderbird.feature.search.legacy.saved.SavedSearch
import net.thunderbird.feature.search.legacy.saved.SavedSearchRepository

private const val KEY = "savedSearches"

internal class DefaultSavedSearchRepository(
    storageProvider: StorageProvider,
    preferenceChangeBroker: PreferenceChangeBroker,
    logger: Logger,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SavedSearchRepository {
    private val storedList = StoredList(
        key = KEY,
        itemSerializer = SavedSearch.serializer(),
        storageProvider = storageProvider,
        preferenceChangeBroker = preferenceChangeBroker,
        ioDispatcher = ioDispatcher,
        logger = logger,
    )

    override val savedSearches: StateFlow<List<SavedSearch>> = storedList.items

    override suspend fun save(savedSearch: SavedSearch) = storedList.update { savedSearches ->
        val existing = savedSearches.find { it.name.equals(savedSearch.name, ignoreCase = true) }
        if (existing == null) {
            savedSearches + savedSearch
        } else {
            savedSearches.map { if (it == existing) savedSearch else it }
        }
    }

    override suspend fun rename(id: String, name: String) = storedList.update { savedSearches ->
        savedSearches.map { if (it.id == id) it.copy(name = name) else it }
    }

    override suspend fun delete(id: String) = storedList.update { savedSearches ->
        savedSearches.filterNot { it.id == id }
    }
}
