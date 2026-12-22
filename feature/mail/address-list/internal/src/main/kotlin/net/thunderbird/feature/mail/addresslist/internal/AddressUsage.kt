package net.thunderbird.feature.mail.addresslist.internal

import java.text.Normalizer
import java.util.Locale

private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
private val AUTOMATED_SENDER_REGEX = Regex(
    "^(.*[._+-])?(no-?_?reply|do-?_?not-?_?reply|mailer-daemon|postmaster|bounces?|notifications?)([._+-].*)?$",
)

/**
 * How an address was used in the messages of an account.
 *
 * @property sentCount The number of messages the user sent to this address.
 * @property receivedCount The number of messages the user received from this address.
 */
internal data class AddressUsage(
    val address: String,
    val name: String?,
    val sentCount: Int = 0,
    val receivedCount: Int = 0,
    val lastUsed: Long = 0,
) {
    val searchText: String get() = (name.orEmpty() + " " + address).toSearchText()
    val isAutomated: Boolean get() = AUTOMATED_SENDER_REGEX.matches(address.substringBefore('@').lowercase(Locale.ROOT))
}

/**
 * Removes the differences that should be ignored when searching, i.e. between upper and lower case, and accents.
 */
internal fun String.toSearchText(): String {
    return Normalizer.normalize(this, Normalizer.Form.NFD).replace(COMBINING_MARKS_REGEX, "").lowercase(Locale.ROOT)
}
