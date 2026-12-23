package net.thunderbird.core.android.account

/**
 * When to download the content of messages that a regular sync left out, e.g. attachments of large messages.
 */
enum class CompleteMessageDownload {
    /** With any connection, including mobile data while roaming. */
    ALWAYS,

    /** With Wi-Fi and mobile data, but not while roaming. */
    WIFI_AND_MOBILE_DATA,

    /** Only with connections that are not metered. */
    WIFI_ONLY,

    NEVER,
}
