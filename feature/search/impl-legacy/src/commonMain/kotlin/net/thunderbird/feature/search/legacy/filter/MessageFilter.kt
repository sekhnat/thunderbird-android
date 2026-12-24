package net.thunderbird.feature.search.legacy.filter

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.thunderbird.feature.search.legacy.SearchConditionTreeNode
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.api.SearchAttribute
import net.thunderbird.feature.search.legacy.api.SearchCondition

/**
 * Narrows down a message list to the messages that match all the chosen criteria.
 *
 * @property date When the messages were sent, or `null` for any date.
 * @property minimumSize The size the messages have at least, or `null` for any size.
 */
@Serializable
data class MessageFilter(
    val isUnreadOnly: Boolean = false,
    val isStarredOnly: Boolean = false,
    val isWithAttachmentsOnly: Boolean = false,
    val date: DateFilter? = null,
    val minimumSize: SizeFilter? = null,
) {
    val isActive: Boolean
        get() = this != MessageFilter()

    /**
     * Whether the same filter matches other messages on another day.
     */
    val dependsOnCurrentDate: Boolean
        get() = date is DateFilter.LastDays

    /**
     * Adds the criteria of this filter to [conditions].
     */
    fun addTo(conditions: SearchConditionTreeNode, today: LocalDate, timeZone: TimeZone): SearchConditionTreeNode {
        return toConditions(today, timeZone)
            .fold(SearchConditionTreeNode.Builder(conditions)) { builder, condition -> builder.and(condition) }
            .build()
    }

    private fun toConditions(today: LocalDate, timeZone: TimeZone): List<SearchCondition> = buildList {
        if (isUnreadOnly) add(SearchCondition(MessageSearchField.READ, SearchAttribute.EQUALS, "0"))
        if (isStarredOnly) add(SearchCondition(MessageSearchField.FLAGGED, SearchAttribute.EQUALS, "1"))
        if (isWithAttachmentsOnly) {
            add(SearchCondition(MessageSearchField.ATTACHMENT_COUNT, SearchAttribute.AT_LEAST, "1"))
        }
        if (date != null) {
            val range = date.toRange(today)
            val start = range.first.atStartOfDayIn(timeZone).toEpochMilliseconds()
            add(SearchCondition(MessageSearchField.DATE, SearchAttribute.AT_LEAST, start.toString()))
            range.last?.let { last ->
                val end = last.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds()
                add(SearchCondition(MessageSearchField.DATE, SearchAttribute.LESS_THAN, end.toString()))
            }
        }
        if (minimumSize != null) {
            add(SearchCondition(MessageSearchField.SIZE, SearchAttribute.AT_LEAST, minimumSize.bytes.toString()))
        }
    }
}

@Serializable
sealed interface DateFilter {
    /**
     * Today and the days before it, always counted from the current day.
     *
     * @property days The number of days including today.
     */
    @Serializable
    @SerialName("last_days")
    data class LastDays(val days: Int) : DateFilter {
        init {
            require(days > 0) { "The current day is always included" }
        }
    }

    /**
     * The days from [first] to [last], including both.
     */
    @Serializable
    @SerialName("range")
    data class Range(val first: LocalDate, val last: LocalDate) : DateFilter
}

/**
 * @property last The last day, or `null` if there's no limit. Messages with a wrong date can be from the future.
 */
private class DateRange(val first: LocalDate, val last: LocalDate?)

private fun DateFilter.toRange(today: LocalDate): DateRange = when (this) {
    is DateFilter.LastDays -> DateRange(first = today.minus(days - 1, DateTimeUnit.DAY), last = null)
    is DateFilter.Range -> DateRange(first, last)
}

@Suppress("MagicNumber")
@Serializable
enum class SizeFilter(val megabytes: Int) {
    OVER_1_MB(1),
    OVER_5_MB(5),
    OVER_10_MB(10),
    ;

    val bytes: Long
        get() = megabytes * 1024L * 1024L
}
