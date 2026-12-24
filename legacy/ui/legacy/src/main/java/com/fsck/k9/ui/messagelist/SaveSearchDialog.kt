package com.fsck.k9.ui.messagelist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.fsck.k9.ui.R
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlined
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import com.fsck.k9.ui.base.R as BaseR

/**
 * Asks for the name of a search.
 *
 * @param existingNames The names of the saved searches. A search with the same name is replaced.
 */
@Composable
internal fun SaveSearchDialog(
    initialName: String,
    existingNames: ImmutableList<String>,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    val isReplacing = existingNames.any { it.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        title = stringResource(R.string.save_search_title),
        confirmText = stringResource(if (isReplacing) R.string.save_search_replace else R.string.save_search_confirm),
        onConfirmClick = { onSave(name.trim()) },
        dismissText = stringResource(BaseR.string.cancel_action),
        onDismissClick = onDismiss,
        onDismissRequest = onDismiss,
        confirmButtonEnabled = name.isNotBlank(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default)) {
            TextFieldOutlined(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.save_search_name),
                isSingleLine = true,
            )
            TextBodyMedium(
                text = stringResource(
                    if (isReplacing) R.string.save_search_replace_hint else R.string.save_search_hint,
                ),
            )
        }
    }
}
