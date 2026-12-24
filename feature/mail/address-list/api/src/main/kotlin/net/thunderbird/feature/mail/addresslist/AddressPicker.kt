package net.thunderbird.feature.mail.addresslist

import androidx.compose.runtime.Composable

/**
 * Lets the user choose people from the [AddressList] to write to.
 */
interface AddressPicker {
    /**
     * Displays the addresses above everything else on the screen.
     *
     * @param field The field that is suggested to add the addresses to.
     */
    @Composable
    fun Content(
        field: RecipientField,
        onChooseAddresses: (addresses: List<KnownAddress>, field: RecipientField) -> Unit,
        onDismiss: () -> Unit,
    )
}

enum class RecipientField {
    TO,
    CC,
    BCC,
}
