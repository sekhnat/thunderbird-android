package com.fsck.k9.ui.messagelist

import net.thunderbird.core.android.account.SortType

/**
 * Loads the results of a search in pages.
 *
 * @property loadMessages Loads up to [MessageListConfig.limit] messages from each account and sorts them. With the
 *   second argument, it uses a slower search that also finds text in the middle of words.
 */
internal class SearchResultLoader(
    private val loadMessages: (config: MessageListConfig, isMatchingWordParts: Boolean) -> List<MessageListItem>,
) {
    fun load(config: MessageListConfig): SearchResults {
        val results = loadPage(config, isMatchingWordParts = false)
        return if (hasResults(results, config)) results else loadPage(config, isMatchingWordParts = true)
    }

    private fun hasResults(results: SearchResults, config: MessageListConfig): Boolean {
        val isOnlyActiveMessage = results.messageListItems.singleOrNull()
            ?.let { it.messageReference == config.activeMessage } == true
        return if (isOnlyActiveMessage) {
            // The active message is always part of the message list, even if it isn't a result.
            loadMessages(config.copy(activeMessage = null, limit = 1), false).isNotEmpty()
        } else {
            results.messageListItems.isNotEmpty()
        }
    }

    private fun loadPage(config: MessageListConfig, isMatchingWordParts: Boolean): SearchResults {
        val limit = config.limit
        if (limit == null || !config.isSortedByDatabase) return loadAll(config, isMatchingWordParts)

        // One more than necessary to find out if there are more
        val messageListItems = loadMessages(config.copy(limit = limit + 1), isMatchingWordParts)
        val page = messageListItems.take(limit)
        val hasMore = messageListItems.size > limit

        val isActiveMessageCutOff = hasMore && config.activeMessage != null &&
            page.none { it.messageReference == config.activeMessage }
        return if (isActiveMessageCutOff) {
            loadAll(config, isMatchingWordParts)
        } else {
            SearchResults(page, hasMore)
        }
    }

    private fun loadAll(config: MessageListConfig, isMatchingWordParts: Boolean): SearchResults {
        return SearchResults(loadMessages(config.copy(limit = null), isMatchingWordParts))
    }

    /**
     * Whether the database returns the messages in the order they are displayed. This is not the case for names from
     * the address book, and for messages that keep their position while they are displayed.
     */
    private val MessageListConfig.isSortedByDatabase: Boolean
        get() = when (sortType) {
            SortType.SORT_SENDER -> false

            SortType.SORT_UNREAD, SortType.SORT_FLAGGED -> sortOverrides.isEmpty()

            SortType.SORT_DATE, SortType.SORT_ARRIVAL, SortType.SORT_SUBJECT, SortType.SORT_ATTACHMENT -> true
        }
}

/**
 * @property hasMore `true` if there are more results than [MessageListConfig.limit].
 */
internal data class SearchResults(
    val messageListItems: List<MessageListItem>,
    val hasMore: Boolean = false,
)
