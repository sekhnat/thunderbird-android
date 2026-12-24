package com.fsck.k9.ui.messagelist

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import app.k9mail.core.ui.compose.testing.ComposeTest
import app.k9mail.core.ui.compose.testing.onNodeWithText
import app.k9mail.core.ui.compose.testing.setContentWithTheme
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.fsck.k9.ui.R
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.Test

class SearchFolderButtonTest : ComposeTest() {
    private val accountId = AccountIdFactory.create()
    private val inbox = SearchFolderOption.SingleFolder(
        folder = SearchFolder(accountId, FolderIdFactory.create()),
        name = "Inbox",
        accountName = "Work",
    )
    private val chooseFolder = SearchFolderOption.ChooseFolder(accountId, accountName = null)
    private val selectedOptions = mutableListOf<SearchFolderOption>()

    @Test
    fun `should show that all folders are searched`() {
        setContent(selected = null)

        onNodeWithText(R.string.search_folder_all).assertIsNotSelected()
    }

    @Test
    fun `should show the name of the selected folder`() {
        setContent(selected = inbox)

        onNodeWithText("Inbox").assertIsSelected()
    }

    @Test
    fun `should report the option chosen in the menu`() {
        // Arrange
        setContent(selected = null)

        // Act
        onNodeWithText(R.string.search_folder_all).performClick()
        onNodeWithText("Inbox (Work)").performClick()
        onNodeWithText(R.string.search_folder_all).performClick()
        onNodeWithText(R.string.search_folder_choose).performClick()

        // Assert
        assertThat(selectedOptions).containsExactly(inbox, chooseFolder)
    }

    @Test
    fun `should not report the option that is already selected`() {
        // Arrange
        setContent(selected = null)

        // Act
        onNodeWithText(R.string.search_folder_all).performClick()
        composeTestRule.onAllNodesWithText(getString(R.string.search_folder_all)).onLast().performClick()

        // Assert
        assertThat(selectedOptions).isEmpty()
    }

    private fun setContent(selected: SearchFolderOption.SingleFolder?) = setContentWithTheme {
        SearchFolderButton(
            menu = SearchFolderMenu(
                selected = selected,
                options = persistentListOf(SearchFolderOption.AllFolders, inbox, chooseFolder),
            ),
            onSelect = { selectedOptions.add(it) },
        )
    }
}
