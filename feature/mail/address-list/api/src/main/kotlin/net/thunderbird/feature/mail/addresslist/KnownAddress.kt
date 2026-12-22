package net.thunderbird.feature.mail.addresslist

/**
 * An email address found in a message, and the name that was used with it.
 */
data class KnownAddress(
    val address: String,
    val name: String? = null,
)
