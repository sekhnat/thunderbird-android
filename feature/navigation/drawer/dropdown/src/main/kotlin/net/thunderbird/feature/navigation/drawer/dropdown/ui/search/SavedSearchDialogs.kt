package net.thunderbird.feature.navigation.drawer.dropdown.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlined
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.feature.navigation.drawer.dropdown.R
import net.thunderbird.feature.navigation.drawer.dropdown.ui.DrawerContract.Event
import net.thunderbird.feature.navigation.drawer.dropdown.ui.DrawerContract.SavedSearchDialog

@Composable
internal fun SavedSearchDialogs(
    dialog: SavedSearchDialog?,
    onEvent: (Event) -> Unit,
) {
    when (dialog) {
        is SavedSearchDialog.Rename -> RenameDialog(
            currentName = dialog.savedSearch.name,
            onRename = { name -> onEvent(Event.OnSavedSearchRenamed(name)) },
            onDismiss = { onEvent(Event.OnSavedSearchDialogDismissed) },
        )

        is SavedSearchDialog.Delete -> AlertDialog(
            title = stringResource(R.string.navigation_drawer_dropdown_saved_search_delete_title),
            text = stringResource(
                R.string.navigation_drawer_dropdown_saved_search_delete_message,
                dialog.savedSearch.name,
            ),
            confirmText = stringResource(R.string.navigation_drawer_dropdown_saved_search_delete),
            onConfirmClick = { onEvent(Event.OnSavedSearchDeleteConfirmed) },
            dismissText = stringResource(R.string.navigation_drawer_dropdown_saved_search_cancel),
            onDismissClick = { onEvent(Event.OnSavedSearchDialogDismissed) },
            onDismissRequest = { onEvent(Event.OnSavedSearchDialogDismissed) },
        )

        null -> Unit
    }
}

@Composable
private fun RenameDialog(
    currentName: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(currentName) }

    AlertDialog(
        title = stringResource(R.string.navigation_drawer_dropdown_saved_search_rename_title),
        confirmText = stringResource(R.string.navigation_drawer_dropdown_saved_search_rename),
        onConfirmClick = { onRename(name) },
        dismissText = stringResource(R.string.navigation_drawer_dropdown_saved_search_cancel),
        onDismissClick = onDismiss,
        onDismissRequest = onDismiss,
        confirmButtonEnabled = name.isNotBlank(),
    ) {
        TextFieldOutlined(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.navigation_drawer_dropdown_saved_search_name),
            isSingleLine = true,
        )
    }
}
