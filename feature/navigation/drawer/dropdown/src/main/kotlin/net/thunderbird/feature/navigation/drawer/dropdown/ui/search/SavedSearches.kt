package net.thunderbird.feature.navigation.drawer.dropdown.ui.search

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.organism.drawer.NavigationDrawerDivider
import net.thunderbird.components.ui.bolt.organism.drawer.NavigationDrawerHeadline
import net.thunderbird.feature.navigation.drawer.dropdown.R
import net.thunderbird.feature.navigation.drawer.dropdown.ui.DrawerContract.Event
import net.thunderbird.feature.search.legacy.saved.SavedSearch

internal fun LazyListScope.savedSearches(savedSearches: ImmutableList<SavedSearch>, onEvent: (Event) -> Unit) {
    item(key = "saved_searches_title") {
        NavigationDrawerDivider()
        NavigationDrawerHeadline(title = stringResource(R.string.navigation_drawer_dropdown_saved_searches_title))
    }
    items(items = savedSearches, key = { "saved_search_${it.id}" }) { savedSearch ->
        SavedSearchListItem(
            savedSearch = savedSearch,
            onClick = { onEvent(Event.OnSavedSearchClick(savedSearch)) },
            onRenameClick = { onEvent(Event.OnRenameSavedSearchClick(savedSearch)) },
            onDeleteClick = { onEvent(Event.OnDeleteSavedSearchClick(savedSearch)) },
        )
    }
}
