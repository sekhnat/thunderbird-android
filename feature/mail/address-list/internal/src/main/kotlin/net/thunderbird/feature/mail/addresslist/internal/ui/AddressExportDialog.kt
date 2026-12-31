package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.button.ButtonSegmentedSingleChoice
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.molecule.input.SwitchInput
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.addresslist.internal.AddressExportFormat
import net.thunderbird.feature.mail.addresslist.internal.AddressExportOptions
import net.thunderbird.feature.mail.addresslist.internal.R
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Event

/**
 * Asks how to export the addresses.
 */
@Composable
internal fun AddressExportDialog(
    options: AddressExportOptions,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    AlertDialog(
        title = stringResource(R.string.address_list_export_title),
        confirmText = stringResource(R.string.address_list_export_confirm_action),
        onConfirmClick = { onEvent(Event.OnExportConfirmed) },
        onDismissRequest = { onEvent(Event.OnExportDismissed) },
        modifier = modifier,
        dismissText = stringResource(R.string.address_list_cancel_action),
        onDismissClick = { onEvent(Event.OnExportDismissed) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double)) {
            ButtonSegmentedSingleChoice(
                onClick = { onEvent(Event.OnExportOptionsChange(options.copy(format = it))) },
                options = AddressExportFormat.entries.toImmutableList(),
                optionTitle = { format ->
                    resources.getString(
                        when (format) {
                            AddressExportFormat.CSV -> R.string.address_list_export_format_csv
                            AddressExportFormat.VCARD -> R.string.address_list_export_format_vcard
                            AddressExportFormat.EMAILS -> R.string.address_list_export_format_emails
                        },
                    )
                },
                selectedOption = options.format,
                modifier = Modifier.fillMaxWidth(),
            )
            TextBodyMedium(
                text = stringResource(
                    when (options.format) {
                        AddressExportFormat.CSV -> R.string.address_list_export_csv_description
                        AddressExportFormat.VCARD -> R.string.address_list_export_vcard_description
                        AddressExportFormat.EMAILS -> R.string.address_list_export_emails_description
                    },
                ),
            )
            SwitchInput(
                text = stringResource(R.string.address_list_export_automated_label),
                checked = options.includeAutomated,
                onCheckedChange = { onEvent(Event.OnExportOptionsChange(options.copy(includeAutomated = it))) },
                contentPadding = PaddingValues(),
            )
        }
    }
}
