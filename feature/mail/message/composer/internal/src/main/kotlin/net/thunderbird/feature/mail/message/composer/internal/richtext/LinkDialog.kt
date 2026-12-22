package net.thunderbird.feature.mail.message.composer.internal.richtext

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlined
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.feature.mail.message.composer.internal.R

/**
 * Asks for the target of a link. An existing link can also be removed.
 */
@Composable
internal fun LinkDialog(
    currentUrl: String?,
    onLinkChange: (String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by rememberSaveable { mutableStateOf(currentUrl.orEmpty()) }
    val url = LinkUrl.fromUserInput(input)
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
    }

    AlertDialog(
        title = stringResource(R.string.rich_text_link_dialog_title),
        confirmText = stringResource(R.string.rich_text_link_dialog_apply_action),
        confirmButtonEnabled = url != null,
        onConfirmClick = { onLinkChange(url) },
        dismissText = stringResource(
            if (currentUrl == null) {
                R.string.rich_text_link_dialog_cancel_action
            } else {
                R.string.rich_text_link_dialog_remove_action
            },
        ),
        onDismissClick = { if (currentUrl == null) onDismiss() else onLinkChange(null) },
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        TextFieldOutlined(
            value = input,
            onValueChange = { input = it },
            label = stringResource(R.string.rich_text_link_dialog_address_label),
            hasError = input.isNotBlank() && url == null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )
    }
}
