package com.fsck.k9.ui.messagelist

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.fsck.k9.ui.R
import org.junit.Test

class MessageListEmptyStateTest {

    @Test
    fun `of should return no results for a search even if folders are unsynced`() {
        val result = MessageListEmptyState.of(isSearch = true, hasUnsyncedFolders = true, isPullToSyncAllowed = true)

        assertThat(result).isEqualTo(MessageListEmptyState.NO_RESULTS)
    }

    @Test
    fun `of should name the field that was searched`() {
        val results = SearchFieldOption.entries.map { searchField ->
            MessageListEmptyState.of(
                isSearch = true,
                hasUnsyncedFolders = false,
                isPullToSyncAllowed = false,
                searchField = searchField,
            )
        }

        assertThat(results).containsExactly(
            MessageListEmptyState.NO_RESULTS,
            MessageListEmptyState.NO_RESULTS_IN_SUBJECT,
            MessageListEmptyState.NO_RESULTS_IN_SENDER,
            MessageListEmptyState.NO_RESULTS_IN_RECIPIENTS,
            MessageListEmptyState.NO_RESULTS_IN_BODY,
            MessageListEmptyState.NO_RESULTS_IN_ATTACHMENTS,
        )
    }

    @Test
    fun `of should name the filter if there is one`() {
        val results = listOf(true, false).map { isSearch ->
            MessageListEmptyState.of(
                isSearch = isSearch,
                hasUnsyncedFolders = false,
                isPullToSyncAllowed = true,
                isFiltered = true,
            )
        }

        assertThat(results).containsExactly(
            MessageListEmptyState.NO_FILTERED_MESSAGES,
            MessageListEmptyState.NO_FILTERED_MESSAGES,
        )
    }

    @Test
    fun `searchFolderHint should name the folders that weren't searched`() {
        fun hint(isSearch: Boolean = true, isSingleFolder: Boolean = false, isLeavingOutFolders: Boolean = true) =
            MessageListEmptyState.searchFolderHint(isSearch, isSingleFolder, isLeavingOutFolders)

        val results = listOf(
            hint(isSingleFolder = false),
            hint(isSingleFolder = true),
            hint(isLeavingOutFolders = false),
            hint(isSearch = false),
        )

        assertThat(results).containsExactly(
            R.string.message_list_empty_search_all_folders_hint,
            R.string.message_list_empty_search_single_folder_hint,
            null,
            null,
        )
    }

    @Test
    fun `of should ask to pull down when folders are unsynced and pull to sync is allowed`() {
        val result = MessageListEmptyState.of(isSearch = false, hasUnsyncedFolders = true, isPullToSyncAllowed = true)

        assertThat(result).isEqualTo(MessageListEmptyState.NOT_SYNCED_PULL_TO_SYNC)
    }

    @Test
    fun `of should not ask to pull down when folders are unsynced but pull to sync isn't allowed`() {
        val result = MessageListEmptyState.of(isSearch = false, hasUnsyncedFolders = true, isPullToSyncAllowed = false)

        assertThat(result).isEqualTo(MessageListEmptyState.NOT_SYNCED)
    }

    @Test
    fun `of should return no messages when all folders are synced`() {
        val result = MessageListEmptyState.of(isSearch = false, hasUnsyncedFolders = false, isPullToSyncAllowed = true)

        assertThat(result).isEqualTo(MessageListEmptyState.NO_MESSAGES)
    }
}
