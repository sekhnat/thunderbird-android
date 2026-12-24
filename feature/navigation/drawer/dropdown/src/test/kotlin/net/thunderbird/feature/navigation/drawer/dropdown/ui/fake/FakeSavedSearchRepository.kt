package net.thunderbird.feature.navigation.drawer.dropdown.ui.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import net.thunderbird.feature.search.legacy.saved.SavedSearch
import net.thunderbird.feature.search.legacy.saved.SavedSearchRepository

internal class FakeSavedSearchRepository : SavedSearchRepository {
    override val savedSearches = MutableStateFlow(emptyList<SavedSearch>())

    override suspend fun save(savedSearch: SavedSearch) {
        savedSearches.update { it + savedSearch }
    }

    override suspend fun rename(id: String, name: String) {
        savedSearches.update { list -> list.map { if (it.id == id) it.copy(name = name) else it } }
    }

    override suspend fun delete(id: String) {
        savedSearches.update { list -> list.filterNot { it.id == id } }
    }
}
