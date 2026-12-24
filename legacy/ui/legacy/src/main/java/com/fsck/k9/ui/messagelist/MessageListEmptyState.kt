package com.fsck.k9.ui.messagelist

import androidx.annotation.StringRes
import com.fsck.k9.ui.R

/**
 * What the message list shows instead of messages when there are none.
 */
internal enum class MessageListEmptyState(
    @get:StringRes val messageResId: Int,
    @get:StringRes val hintResId: Int? = null,
) {
    NO_MESSAGES(R.string.message_list_empty),
    NO_RESULTS(R.string.message_list_empty_search),
    NO_RESULTS_IN_SUBJECT(R.string.message_list_empty_search_subject, R.string.message_list_empty_search_field_hint),
    NO_RESULTS_IN_SENDER(R.string.message_list_empty_search_sender, R.string.message_list_empty_search_field_hint),
    NO_RESULTS_IN_RECIPIENTS(
        R.string.message_list_empty_search_recipients,
        R.string.message_list_empty_search_field_hint,
    ),
    NO_RESULTS_IN_BODY(R.string.message_list_empty_search_body, R.string.message_list_empty_search_field_hint),
    NO_RESULTS_IN_ATTACHMENTS(
        R.string.message_list_empty_search_attachments,
        R.string.message_list_empty_search_field_hint,
    ),
    NO_FILTERED_MESSAGES(R.string.message_list_empty_filter, R.string.message_list_empty_filter_hint),
    NOT_SYNCED(R.string.message_list_not_synced),
    NOT_SYNCED_PULL_TO_SYNC(R.string.message_list_not_synced, R.string.message_list_not_synced_hint),
    ;

    companion object {
        fun of(
            isSearch: Boolean,
            hasUnsyncedFolders: Boolean,
            isPullToSyncAllowed: Boolean,
            searchField: SearchFieldOption = SearchFieldOption.EVERYTHING,
            isFiltered: Boolean = false,
        ): MessageListEmptyState {
            return when {
                isFiltered -> NO_FILTERED_MESSAGES
                isSearch -> noResultsIn(searchField)
                hasUnsyncedFolders && isPullToSyncAllowed -> NOT_SYNCED_PULL_TO_SYNC
                hasUnsyncedFolders -> NOT_SYNCED
                else -> NO_MESSAGES
            }
        }

        /**
         * Returns the text that explains which folders a search without results didn't look in, or `null` if there
         * are none.
         */
        @StringRes
        fun searchFolderHint(isSearch: Boolean, isSingleFolder: Boolean, isLeavingOutFolders: Boolean): Int? = when {
            !isSearch -> null
            isSingleFolder -> R.string.message_list_empty_search_single_folder_hint
            isLeavingOutFolders -> R.string.message_list_empty_search_all_folders_hint
            else -> null
        }

        private fun noResultsIn(searchField: SearchFieldOption) = when (searchField) {
            SearchFieldOption.EVERYTHING -> NO_RESULTS
            SearchFieldOption.SUBJECT -> NO_RESULTS_IN_SUBJECT
            SearchFieldOption.SENDER -> NO_RESULTS_IN_SENDER
            SearchFieldOption.RECIPIENTS -> NO_RESULTS_IN_RECIPIENTS
            SearchFieldOption.BODY -> NO_RESULTS_IN_BODY
            SearchFieldOption.ATTACHMENTS -> NO_RESULTS_IN_ATTACHMENTS
        }
    }
}
