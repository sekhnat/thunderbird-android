package net.thunderbird.feature.navigation.drawer.dropdown.ui

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.feature.navigation.drawer.api.NavigationDrawerExternalContract.DrawerConfig
import net.thunderbird.feature.navigation.drawer.dropdown.domain.entity.DisplayTreeFolder
import net.thunderbird.feature.navigation.drawer.dropdown.ui.DrawerContract.State
import net.thunderbird.feature.search.legacy.saved.SavedSearch
import org.junit.Test

internal class DrawerStateTest {

    @Test
    fun `should set default values`() {
        val state = State()

        assertThat(state).isEqualTo(
            State(
                config = DrawerConfig(
                    showUnifiedFolders = false,
                    showStarredCount = false,
                    expandAllFolder = false,
                ),
                showAccountSelector = true,
                accounts = persistentListOf(),
                selectedAccountId = null,
                rootFolder = DisplayTreeFolder(
                    displayFolder = null,
                    displayName = null,
                    totalUnreadCount = 0,
                    totalStarredCount = 0,
                    children = persistentListOf(),
                ),
                folders = persistentListOf(),
                selectedFolderId = null,
                isLoading = false,
            ),
        )
    }

    @Test
    fun `should show saved searches below the unified folders`() {
        val testSubject = State(
            accounts = persistentListOf(FakeData.UNIFIED_DISPLAY_ACCOUNT, FakeData.MAIL_DISPLAY_ACCOUNT),
            savedSearches = persistentListOf(SAVED_SEARCH),
        )

        val results = testSubject.accounts.map { testSubject.copy(selectedAccountId = it.id).isShowSavedSearches }

        assertThat(results).containsExactly(true, false)
    }

    @Test
    fun `should show saved searches in every account without unified folders`() {
        val testSubject = State(
            accounts = persistentListOf(FakeData.MAIL_DISPLAY_ACCOUNT),
            selectedAccountId = FakeData.MAIL_DISPLAY_ACCOUNT.id,
            savedSearches = persistentListOf(SAVED_SEARCH),
        )

        assertThat(testSubject.isShowSavedSearches).isTrue()
        assertThat(testSubject.copy(savedSearches = persistentListOf()).isShowSavedSearches).isFalse()
    }
}

private val SAVED_SEARCH = SavedSearch(id = "1", name = "Trips", query = "flight")
