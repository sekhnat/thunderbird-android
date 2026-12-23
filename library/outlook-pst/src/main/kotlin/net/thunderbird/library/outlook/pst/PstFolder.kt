package net.thunderbird.library.outlook.pst

/**
 * @property path The names of the parent folders, followed by the name of this folder.
 * @property containsMail Whether the folder is meant for emails, and not for something else like contacts.
 * @property messageIds The IDs of all items in the folder. In rare cases, this includes other items than emails.
 * @property totalSize The approximate size of the items in bytes.
 */
class PstFolder internal constructor(
    val id: Int,
    val path: List<String>,
    val type: Type,
    val containsMail: Boolean,
    val messageIds: List<Int>,
    val totalSize: Long,
) {
    val name: String get() = path.last()

    enum class Type {
        REGULAR,
        DELETED_ITEMS,
        JUNK,
    }
}
