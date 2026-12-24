package net.thunderbird.feature.navigation.drawer.dropdown.ui.search

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.DropdownMenuBox
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.icon.Icon
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.organism.drawer.NavigationDrawerItem
import net.thunderbird.feature.navigation.drawer.dropdown.R
import net.thunderbird.feature.search.legacy.saved.SavedSearch

private enum class SavedSearchAction(@get:StringRes val labelResId: Int) {
    RENAME(R.string.navigation_drawer_dropdown_saved_search_rename),
    DELETE(R.string.navigation_drawer_dropdown_saved_search_delete),
}

@Composable
internal fun SavedSearchListItem(
    savedSearch: SavedSearch,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationDrawerItem(
        label = savedSearch.name,
        selected = false,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        icon = { Icon(imageVector = Icons.Outlined.Search) },
        badge = {
            ActionMenu(
                savedSearch = savedSearch,
                onSelect = { action ->
                    when (action) {
                        SavedSearchAction.RENAME -> onRenameClick()
                        SavedSearchAction.DELETE -> onDeleteClick()
                    }
                },
            )
        },
    )
}

@Composable
private fun ActionMenu(savedSearch: SavedSearch, onSelect: (SavedSearchAction) -> Unit) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current

    DropdownMenuBox(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        options = SavedSearchAction.entries.toImmutableList(),
        onItemSelected = { action ->
            isExpanded = false
            onSelect(action)
        },
        optionToString = { action -> resources.getString(action.labelResId) },
    ) {
        ButtonIcon(
            onClick = { isExpanded = true },
            imageVector = Icons.Outlined.MoreVert,
            contentDescription = stringResource(
                R.string.navigation_drawer_dropdown_saved_search_options,
                savedSearch.name,
            ),
        )
    }
}
