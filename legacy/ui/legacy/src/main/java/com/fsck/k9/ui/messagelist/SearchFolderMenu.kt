package com.fsck.k9.ui.messagelist

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * A folder to search in.
 */
internal data class SearchFolder(
    val accountId: AccountId,
    val folderId: FolderId,
)

/**
 * The entries of the menu to choose in which folder to search.
 */
internal sealed interface SearchFolderOption {
    data object AllFolders : SearchFolderOption

    /**
     * @property accountName The name of the folder's account, or `null` if there's only one account.
     */
    data class SingleFolder(
        val folder: SearchFolder,
        val name: String,
        val accountName: String?,
    ) : SearchFolderOption

    /**
     * Opens the list with all folders of an account.
     *
     * @property accountName The name of the account, or `null` if there's only one account.
     */
    data class ChooseFolder(
        val accountId: AccountId,
        val accountName: String?,
    ) : SearchFolderOption
}

/**
 * @property selected The folder that is searched, or `null` if all folders are searched.
 */
internal data class SearchFolderMenu(
    val selected: SearchFolderOption.SingleFolder?,
    val options: ImmutableList<SearchFolderOption>,
) {
    companion object {
        /**
         * @param accountNames The names of all accounts.
         * @param selected The folder that is searched, or `null` if all folders are searched.
         * @param startedFrom The folder that was displayed when the user started the search.
         * @param folderName Returns the name of a folder, or `null` if it doesn't exist.
         */
        fun create(
            accountNames: Map<AccountId, String>,
            selected: SearchFolder?,
            startedFrom: SearchFolder?,
            folderName: (SearchFolder) -> String?,
        ): SearchFolderMenu {
            val hasMultipleAccounts = accountNames.size > 1
            val folders = listOfNotNull(startedFrom, selected)
                .distinct()
                .mapNotNull { folder ->
                    folderName(folder)?.let { name ->
                        SearchFolderOption.SingleFolder(
                            folder = folder,
                            name = name,
                            accountName = accountNames[folder.accountId].takeIf { hasMultipleAccounts },
                        )
                    }
                }
            val chooseFolder = accountNames.map { (accountId, accountName) ->
                SearchFolderOption.ChooseFolder(accountId, accountName.takeIf { hasMultipleAccounts })
            }

            return SearchFolderMenu(
                selected = folders.firstOrNull { it.folder == selected },
                options = (listOf(SearchFolderOption.AllFolders) + folders + chooseFolder).toImmutableList(),
            )
        }
    }
}
