package net.thunderbird.feature.search.legacy.saved

import kotlinx.serialization.Serializable
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.filter.MessageFilter

/**
 * A search the user keeps to run it again.
 *
 * @property query What the user searched for.
 * @property field The part of the messages to search in.
 * @property folder The folder to search in, or `null` to search in all folders.
 */
@Serializable
data class SavedSearch(
    val id: String,
    val name: String,
    val query: String,
    val field: MessageSearchField = MessageSearchField.ANY_TEXT,
    val folder: SavedSearchFolder? = null,
    val filter: MessageFilter = MessageFilter(),
) {
    /** What the user searches for is private, so it must not end up in logs. */
    override fun toString(): String = "SavedSearch(id=$id)"
}

/**
 * Names a folder in a way that still works after the settings were imported on another device, where the same folder
 * has another ID.
 */
@Serializable
data class SavedSearchFolder(
    val accountId: AccountId,
    val folderServerId: String,
)
