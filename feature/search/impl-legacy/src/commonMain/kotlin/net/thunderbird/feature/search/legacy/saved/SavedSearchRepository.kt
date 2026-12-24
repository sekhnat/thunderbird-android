package net.thunderbird.feature.search.legacy.saved

import kotlinx.coroutines.flow.StateFlow

interface SavedSearchRepository {
    val savedSearches: StateFlow<List<SavedSearch>>

    /**
     * Adds a search, or replaces the one with the same name.
     */
    suspend fun save(savedSearch: SavedSearch)

    suspend fun rename(id: String, name: String)

    suspend fun delete(id: String)
}
