package com.fsck.k9.ui.messagelist

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fsck.k9.ui.R
import net.thunderbird.components.ui.bolt.atom.DropdownMenuBox
import net.thunderbird.components.ui.bolt.atom.chip.ChipFilter
import net.thunderbird.components.ui.bolt.atom.icon.Icons

private val MAX_WIDTH = 200.dp

/**
 * Shows in which folder the search looks, and lets the user choose another one.
 */
@Composable
internal fun SearchFolderButton(
    menu: SearchFolderMenu,
    onSelect: (SearchFolderOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current

    DropdownMenuBox(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        options = menu.options,
        onItemSelected = { option ->
            isExpanded = false
            if (option != (menu.selected ?: SearchFolderOption.AllFolders)) onSelect(option)
        },
        modifier = modifier,
        optionToString = { option ->
            when (option) {
                SearchFolderOption.AllFolders -> resources.getString(R.string.search_folder_all)

                is SearchFolderOption.SingleFolder -> option.accountName?.let { accountName ->
                    resources.getString(R.string.search_folder_name_with_account, option.name, accountName)
                } ?: option.name

                is SearchFolderOption.ChooseFolder -> option.accountName?.let { accountName ->
                    resources.getString(R.string.search_folder_choose_in_account, accountName)
                } ?: resources.getString(R.string.search_folder_choose)
            }
        },
    ) {
        ChipFilter(
            text = menu.selected?.name ?: stringResource(R.string.search_folder_all),
            selected = menu.selected != null,
            onClick = { isExpanded = true },
            modifier = Modifier.widthIn(max = MAX_WIDTH),
            trailingIcon = Icons.Outlined.ExpandMore,
        )
    }
}
