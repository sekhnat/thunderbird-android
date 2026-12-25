package net.thunderbird.feature.mail.messagefile.internal.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.molecule.ErrorView
import net.thunderbird.components.ui.bolt.molecule.LoadingView
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.messagefile.MessageFileBody
import net.thunderbird.feature.mail.messagefile.MessageFileError
import net.thunderbird.feature.mail.messagefile.MessageFileSource
import net.thunderbird.feature.mail.messagefile.internal.R
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Dialog
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Event
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.State

@Composable
internal fun MessageFileContent(
    state: State,
    body: MessageFileBody,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(contentPadding)) {
        when {
            state.error != null -> ErrorView(title = state.error.text(), modifier = Modifier.weight(1f))

            state.file != null -> {
                if (state.file.isEncrypted) EncryptedNotice()
                body.Content(file = state.file, modifier = Modifier.weight(1f))
            }

            else -> LoadingView(modifier = Modifier.weight(1f))
        }
    }

    when (val dialog = state.dialog) {
        is Dialog.ChooseAccount -> AccountDialog(
            accounts = dialog.accounts,
            onAccountClick = { onEvent(Event.OnAccountClick(it)) },
            onDismiss = { onEvent(Event.OnDialogDismissed) },
        )

        is Dialog.ConfirmUpload -> AlertDialog(
            title = stringResource(R.string.message_file_upload_dialog_title),
            text = stringResource(R.string.message_file_upload_dialog_text, dialog.folder.name),
            confirmText = stringResource(R.string.message_file_upload_action),
            onConfirmClick = { onEvent(Event.OnUploadConfirmed) },
            onDismissRequest = { onEvent(Event.OnDialogDismissed) },
            dismissText = stringResource(R.string.message_file_cancel_action),
            onDismissClick = { onEvent(Event.OnDialogDismissed) },
        )

        null -> Unit
    }
}

@Composable
private fun EncryptedNotice(modifier: Modifier = Modifier) {
    TextBodyMedium(
        text = stringResource(R.string.message_file_encrypted_notice),
        color = BoltTheme.colors.error,
        modifier = modifier.fillMaxWidth().padding(BoltTheme.spacings.double),
    )
}

@Composable
private fun AccountDialog(
    accounts: ImmutableList<MessageFileSource.Account>,
    onAccountClick: (AccountId) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        title = stringResource(R.string.message_file_account_dialog_title),
        confirmText = stringResource(R.string.message_file_cancel_action),
        onConfirmClick = onDismiss,
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.Start,
        ) {
            accounts.forEach { account ->
                ButtonText(text = account.name, onClick = { onAccountClick(account.id) })
            }
        }
    }
}

@Composable
private fun MessageFileError.text(): String = stringResource(
    when (this) {
        MessageFileError.UNAVAILABLE -> R.string.message_file_error_unavailable
        MessageFileError.NOT_A_MESSAGE -> R.string.message_file_error_not_a_message
        MessageFileError.DAMAGED -> R.string.message_file_error_damaged
        MessageFileError.TOO_LARGE -> R.string.message_file_error_too_large
        MessageFileError.STORAGE_FULL -> R.string.message_file_error_storage_full
    },
)
