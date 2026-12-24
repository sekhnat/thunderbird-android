package net.thunderbird.feature.mail.addresslist.internal

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import net.thunderbird.feature.mail.addresslist.AddressPicker
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.RecipientField
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressPickerScreen

internal class DefaultAddressPicker : AddressPicker {
    @Composable
    override fun Content(
        field: RecipientField,
        onChooseAddresses: (addresses: List<KnownAddress>, field: RecipientField) -> Unit,
        onDismiss: () -> Unit,
    ) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            @Suppress("DEPRECATION") // Needed for the insets of the keyboard before Android 11.
            SideEffect { window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }

            AddressPickerScreen(field, onChooseAddresses, onBack = onDismiss)
        }
    }
}
