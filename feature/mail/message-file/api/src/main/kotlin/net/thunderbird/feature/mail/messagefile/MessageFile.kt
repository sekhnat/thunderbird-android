package net.thunderbird.feature.mail.messagefile

/**
 * An email that was opened from a file, and isn't part of a folder.
 *
 * @property id Refers to the contents. They are available until [MessageFileSource.close] is called.
 * @property isEncrypted Whether the text can't be displayed.
 */
data class MessageFile(
    val id: String,
    val isEncrypted: Boolean,
)

enum class MessageFileError {
    /** The file no longer exists, or can't be accessed. */
    UNAVAILABLE,

    /** The file is something else than an email, for example a contact. */
    NOT_A_MESSAGE,

    /** The file is damaged. */
    DAMAGED,

    TOO_LARGE,

    /** There is not enough space for the contents. */
    STORAGE_FULL,
}
