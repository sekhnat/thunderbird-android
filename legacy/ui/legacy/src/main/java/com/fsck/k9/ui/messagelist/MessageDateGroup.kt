package com.fsck.k9.ui.messagelist

import androidx.annotation.StringRes
import com.fsck.k9.ui.R
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

private const val DAYS_PER_WEEK = 7

/**
 * The headings of a message list that is sorted by date, from the newest to the oldest messages.
 */
enum class MessageDateGroup(@get:StringRes val labelResId: Int) {
    /** Also contains messages from the future, which have a wrong date. */
    TODAY(R.string.message_date_group_today),
    YESTERDAY(R.string.message_date_group_yesterday),
    THIS_WEEK(R.string.message_date_group_this_week),
    LAST_WEEK(R.string.message_date_group_last_week),
    THIS_MONTH(R.string.message_date_group_this_month),
    LAST_MONTH(R.string.message_date_group_last_month),
    OLDER(R.string.message_date_group_older),
}

/**
 * Converts a day of [java.util.Calendar], where a week starts with 1 for Sunday.
 */
internal fun Int.toDayOfWeek(): DayOfWeek = DayOfWeek(isoDayNumber = (this - 2).mod(DAYS_PER_WEEK) + 1)

/**
 * Puts the messages of a list under headings.
 */
internal class MessageDateGrouper(
    today: LocalDate,
    timeZone: TimeZone,
    firstDayOfWeek: DayOfWeek,
) {
    /** The first day of each group, except for the last group. */
    private val groupStarts: List<Pair<MessageDateGroup, Long>>

    init {
        val daysSinceStartOfWeek = (today.dayOfWeek.isoDayNumber - firstDayOfWeek.isoDayNumber).mod(DAYS_PER_WEEK)
        val startOfWeek = today.minus(daysSinceStartOfWeek, DateTimeUnit.DAY)
        val startOfMonth = LocalDate(today.year, today.month, day = 1)
        groupStarts = listOf(
            MessageDateGroup.TODAY to today,
            MessageDateGroup.YESTERDAY to today.minus(1, DateTimeUnit.DAY),
            MessageDateGroup.THIS_WEEK to startOfWeek,
            MessageDateGroup.LAST_WEEK to startOfWeek.minus(1, DateTimeUnit.WEEK),
            MessageDateGroup.THIS_MONTH to startOfMonth,
            MessageDateGroup.LAST_MONTH to startOfMonth.minus(1, DateTimeUnit.MONTH),
        ).map { (group, date) -> group to date.atStartOfDayIn(timeZone).toEpochMilliseconds() }
    }

    fun groupOf(timestamp: Long): MessageDateGroup {
        return groupStarts.firstOrNull { (_, start) -> timestamp >= start }?.first ?: MessageDateGroup.OLDER
    }

    /**
     * @param messages The messages, sorted by [timestampOf].
     * @param collapsedGroups The groups to only show the heading of.
     * @param hasMore Whether [messages] is only the first part of the list.
     */
    fun createViewItems(
        messages: List<MessageListItem>,
        collapsedGroups: Set<MessageDateGroup>,
        hasMore: Boolean,
        timestampOf: (MessageListItem) -> Long,
    ): List<MessageListViewItem> {
        val messagesByGroup = messages.groupBy { groupOf(timestampOf(it)) }.toList()

        return messagesByGroup.flatMapIndexed { index, (group, groupMessages) ->
            val isCollapsed = group in collapsedGroups
            val heading = MessageListViewItem.DateGroupHeading(
                group = group,
                messageCount = groupMessages.size,
                isIncomplete = hasMore && index == messagesByGroup.lastIndex,
                isCollapsed = isCollapsed,
            )
            if (isCollapsed) {
                listOf(heading)
            } else {
                listOf(heading) + groupMessages.map { MessageListViewItem.Message(it) }
            }
        }
    }
}
