package net.thunderbird.library.outlook.pst

/**
 * @property emailAddress The email address. For people using the same Exchange server as the user, it can be missing.
 */
data class PstAddress(val name: String?, val emailAddress: String?)

data class PstRecipient(val type: Type, val address: PstAddress) {
    enum class Type {
        TO,
        CC,
        BCC,
    }
}

/**
 * @param type The type of [address]. For internal recipients, that is not an email address, but something like
 *   "/O=COMPANY/OU=.../CN=NAME".
 */
internal fun createAddress(name: String?, type: String?, address: String?, smtpAddress: String?): PstAddress? {
    val isEmailAddress = address != null && '@' in address && !type.equals("EX", ignoreCase = true)
    val emailAddress = (if (isEmailAddress) address else smtpAddress)?.trim()?.ifEmpty { null }
    val displayName = name?.trim()?.ifEmpty { null }
    return if (emailAddress == null && displayName == null) null else PstAddress(displayName, emailAddress)
}
