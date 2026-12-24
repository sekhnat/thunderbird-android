package com.fsck.k9.activity.compose

import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message.RecipientType
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.mail.addresslist.AddressPicker
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.RecipientField
import org.koin.android.ext.android.inject

private const val STATE_FIELD = "addressPickerField"

/**
 * Lets the user add people from the list of collected addresses.
 */
internal class AddressPickerPresenter(
    activity: ComponentActivity,
    openButton: View,
    dialogView: ComposeView,
    private val recipientPresenter: RecipientPresenter,
    isDarkTheme: Boolean,
    private val onRecipientsAdded: Runnable,
) {
    private val addressPicker: AddressPicker by activity.inject()
    private val themeProvider: FeatureThemeProvider by activity.inject()

    /** The field the addresses are added to, or `null` while the list is closed. */
    private var field by mutableStateOf<RecipientField?>(null)

    init {
        openButton.setOnClickListener { field = recipientPresenter.focusedRecipientType.toRecipientField() }
        dialogView.setContent {
            field?.let { field ->
                themeProvider.WithTheme(darkTheme = isDarkTheme) {
                    addressPicker.Content(field, ::addRecipients, onDismiss = ::close)
                }
            }
        }
    }

    fun onSaveInstanceState(outState: Bundle) = outState.putString(STATE_FIELD, field?.name)

    fun onRestoreInstanceState(savedInstanceState: Bundle) {
        field = savedInstanceState.getString(STATE_FIELD)?.let { RecipientField.valueOf(it) }
    }

    private fun addRecipients(addresses: List<KnownAddress>, field: RecipientField) {
        close()
        recipientPresenter.addRecipients(field.toRecipientType(), addresses.map { Address(it.address, it.name) })
        onRecipientsAdded.run()
    }

    private fun close() {
        field = null
    }
}

private fun RecipientType.toRecipientField() = when (this) {
    RecipientType.CC -> RecipientField.CC
    RecipientType.BCC -> RecipientField.BCC
    else -> RecipientField.TO
}

private fun RecipientField.toRecipientType() = when (this) {
    RecipientField.TO -> RecipientType.TO
    RecipientField.CC -> RecipientType.CC
    RecipientField.BCC -> RecipientType.BCC
}
