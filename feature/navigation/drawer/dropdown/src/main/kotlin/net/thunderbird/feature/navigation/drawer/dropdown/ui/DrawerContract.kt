package net.thunderbird.feature.navigation.drawer.dropdown.ui

import androidx.compose.runtime.Stable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderRole
import net.thunderbird.feature.navigation.drawer.api.NavigationDrawerExternalContract.DrawerConfig
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.DisplayAccount
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.DisplayFolder
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.DisplayTreeFolder
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.UnifiedDisplayAccount
import net.thunderbird.feature.search.legacy.saved.SavedSearch

internal interface DrawerContract {

    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    @Stable
    data class State(
        val config: DrawerConfig = DrawerConfig(
            showUnifiedFolders = false,
            showStarredCount = false,
            expandAllFolder = false,
        ),
        val showAccountSelector: Boolean = true,
        val accounts: ImmutableList<DisplayAccount> = persistentListOf(),
        val selectedAccountId: AccountId? = null,
        val rootFolder: DisplayTreeFolder = DisplayTreeFolder(
            displayFolder = null,
            displayName = null,
            totalUnreadCount = 0,
            totalStarredCount = 0,
            children = persistentListOf(),
        ),
        val folders: ImmutableList<DisplayFolder> = persistentListOf(),
        val selectedFolderId: String? = null,
        val selectedFolder: DisplayFolder? = null,
        val showAccountSelection: Boolean = false,
        val isLoading: Boolean = false,
        val savedSearches: ImmutableList<SavedSearch> = persistentListOf(),
        val savedSearchDialog: SavedSearchDialog? = null,
    ) {
        /**
         * Saved searches are listed below the unified folders, or below the folders of each account if there are no
         * unified folders.
         */
        val isShowSavedSearches: Boolean
            get() {
                val unifiedAccount = accounts.firstOrNull { it is UnifiedDisplayAccount }
                val isShowingUnifiedAccount = unifiedAccount?.id == selectedAccountId
                return savedSearches.isNotEmpty() && (unifiedAccount == null || isShowingUnifiedAccount)
            }
    }

    sealed interface SavedSearchDialog {
        val savedSearch: SavedSearch

        data class Rename(override val savedSearch: SavedSearch) : SavedSearchDialog
        data class Delete(override val savedSearch: SavedSearch) : SavedSearchDialog
    }

    sealed interface Event {
        data class SelectAccount(val accountId: AccountId?) : Event
        data class SelectFolder(val folderId: String?) : Event
        data class OnAccountClick(val account: DisplayAccount) : Event
        data class OnAccountViewClick(val account: DisplayAccount) : Event
        data class OnFolderClick(val folder: DisplayFolder) : Event
        data object OnAccountSelectorClick : Event
        data object OnSettingsClick : Event
        data object OnSyncAccount : Event
        data object OnSyncAllAccounts : Event
        data object OnAddAccountClick : Event
        data class OnSavedSearchClick(val savedSearch: SavedSearch) : SavedSearchEvent
        data class OnRenameSavedSearchClick(val savedSearch: SavedSearch) : SavedSearchEvent
        data class OnDeleteSavedSearchClick(val savedSearch: SavedSearch) : SavedSearchEvent
        data class OnSavedSearchRenamed(val name: String) : SavedSearchEvent
        data object OnSavedSearchDeleteConfirmed : SavedSearchEvent
        data object OnSavedSearchDialogDismissed : SavedSearchEvent
    }

    sealed interface SavedSearchEvent : Event

    sealed interface Effect {
        data class OpenAccount(val accountId: AccountId) : Effect
        data class OpenFolder(val accountId: AccountId, val folderId: FolderId) : Effect
        data class OpenUnifiedFolder(val role: FolderRole) : Effect
        data class OpenSavedSearch(val savedSearch: SavedSearch) : Effect
        data object OpenSettings : Effect
        data object OpenAddAccount : Effect
        data object CloseDrawer : Effect
    }
}
