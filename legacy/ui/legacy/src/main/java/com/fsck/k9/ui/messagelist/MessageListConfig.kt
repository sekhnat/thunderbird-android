package com.fsck.k9.ui.messagelist

import app.k9mail.legacy.message.controller.MessageReference
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import net.thunderbird.core.android.account.SortType
import net.thunderbird.feature.mail.message.list.color.MessageColorRule
import net.thunderbird.feature.search.legacy.LocalMessageSearch
import net.thunderbird.feature.search.legacy.filter.MessageFilter

/**
 * @property limit The number of messages to load, or `null` to load all messages. Only applies to search results.
 * @property today The day [filter] counts from. It is part of the config, so the list is loaded again on another day.
 */
data class MessageListConfig(
    val search: LocalMessageSearch,
    val showingThreadedList: Boolean,
    val sortType: SortType,
    val sortAscending: Boolean,
    val sortDateAscending: Boolean,
    val activeMessage: MessageReference?,
    val sortOverrides: Map<MessageReference, MessageSortOverride>,
    val limit: Int? = null,
    val filter: MessageFilter = MessageFilter(),
    val colorRules: List<MessageColorRule> = emptyList(),
    val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault()),
)

data class MessageSortOverride(
    val isRead: Boolean,
    val isStarred: Boolean,
)
