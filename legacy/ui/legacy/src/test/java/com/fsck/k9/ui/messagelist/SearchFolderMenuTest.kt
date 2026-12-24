package com.fsck.k9.ui.messagelist

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.Test

class SearchFolderMenuTest {
    private val workId = AccountIdFactory.create()
    private val homeId = AccountIdFactory.create()
    private val inbox = SearchFolder(workId, FolderIdFactory.create())
    private val archive = SearchFolder(homeId, FolderIdFactory.create())
    private val folderNames = mapOf(inbox to "Inbox", archive to "Archive")

    @Test
    fun `should offer all folders, the folder the search was started from, and the folder list`() {
        val result = createMenu(accountNames = mapOf(workId to "Work"), startedFrom = inbox)

        assertThat(result.selected).isNull()
        assertThat(result.options).containsExactly(
            SearchFolderOption.AllFolders,
            SearchFolderOption.SingleFolder(inbox, name = "Inbox", accountName = null),
            SearchFolderOption.ChooseFolder(workId, accountName = null),
        )
    }

    @Test
    fun `should name the accounts when there are several`() {
        val result = createMenu(selected = archive, startedFrom = inbox)

        assertThat(result.options).containsExactly(
            SearchFolderOption.AllFolders,
            SearchFolderOption.SingleFolder(inbox, name = "Inbox", accountName = "Work"),
            SearchFolderOption.SingleFolder(archive, name = "Archive", accountName = "Home"),
            SearchFolderOption.ChooseFolder(workId, accountName = "Work"),
            SearchFolderOption.ChooseFolder(homeId, accountName = "Home"),
        )
    }

    @Test
    fun `should show the selected folder only once when the search was started from it`() {
        val result = createMenu(selected = inbox, startedFrom = inbox)

        val inboxOption = SearchFolderOption.SingleFolder(inbox, name = "Inbox", accountName = "Work")
        assertThat(result.selected).isEqualTo(inboxOption)
        assertThat(result.options.filterIsInstance<SearchFolderOption.SingleFolder>()).containsExactly(inboxOption)
    }

    @Test
    fun `should leave out folders that don't exist anymore`() {
        val result = createMenu(startedFrom = SearchFolder(workId, FolderIdFactory.create()))

        assertThat(result.options).containsExactly(
            SearchFolderOption.AllFolders,
            SearchFolderOption.ChooseFolder(workId, accountName = "Work"),
            SearchFolderOption.ChooseFolder(homeId, accountName = "Home"),
        )
    }

    private fun createMenu(
        accountNames: Map<AccountId, String> = mapOf(workId to "Work", homeId to "Home"),
        selected: SearchFolder? = null,
        startedFrom: SearchFolder? = null,
    ) = SearchFolderMenu.create(accountNames, selected, startedFrom, folderNames::get)
}
