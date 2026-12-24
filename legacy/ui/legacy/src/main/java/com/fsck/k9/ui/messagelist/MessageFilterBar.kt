package com.fsck.k9.ui.messagelist

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.fsck.k9.ui.R
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import net.thunderbird.components.ui.bolt.atom.DropdownMenuBox
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.chip.ChipFilter
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.search.legacy.filter.DateFilter
import net.thunderbird.feature.search.legacy.filter.MessageFilter
import net.thunderbird.feature.search.legacy.filter.SizeFilter

private const val LAST_WEEK_DAYS = 7
private const val LAST_MONTH_DAYS = 30

/**
 * Lets the user choose which messages of the list to show. All chosen criteria apply at the same time.
 *
 * @param onChooseDates Lets the user choose the first and the last day.
 */
@Composable
internal fun MessageFilterBar(
    filter: MessageFilter,
    onFilterChange: (MessageFilter) -> Unit,
    onChooseDates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = BoltTheme.spacings.double),
            horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        ) {
            ChipFilter(
                text = stringResource(R.string.message_filter_unread),
                selected = filter.isUnreadOnly,
                onClick = { onFilterChange(filter.copy(isUnreadOnly = !filter.isUnreadOnly)) },
            )
            ChipFilter(
                text = stringResource(R.string.message_filter_starred),
                selected = filter.isStarredOnly,
                onClick = { onFilterChange(filter.copy(isStarredOnly = !filter.isStarredOnly)) },
            )
            ChipFilter(
                text = stringResource(R.string.message_filter_attachments),
                selected = filter.isWithAttachmentsOnly,
                onClick = { onFilterChange(filter.copy(isWithAttachmentsOnly = !filter.isWithAttachmentsOnly)) },
            )
            DateFilterButton(
                date = filter.date,
                onDateChange = { onFilterChange(filter.copy(date = it)) },
                onChooseDates = onChooseDates,
            )
            SizeFilterButton(
                size = filter.minimumSize,
                onSizeChange = { onFilterChange(filter.copy(minimumSize = it)) },
            )
        }
    }
}

private enum class DateOption(val date: DateFilter?, @get:StringRes val labelResId: Int) {
    ANY(null, R.string.message_filter_date_any),
    TODAY(DateFilter.LastDays(1), R.string.message_filter_date_today),
    LAST_WEEK(DateFilter.LastDays(LAST_WEEK_DAYS), R.string.message_filter_date_last_7_days),
    LAST_MONTH(DateFilter.LastDays(LAST_MONTH_DAYS), R.string.message_filter_date_last_30_days),
    CHOOSE(null, R.string.message_filter_date_choose),
}

@Composable
private fun DateFilterButton(
    date: DateFilter?,
    onDateChange: (DateFilter?) -> Unit,
    onChooseDates: () -> Unit,
) {
    val resources = LocalResources.current
    MenuButton(
        text = when (date) {
            null -> stringResource(R.string.message_filter_date)
            is DateFilter.LastDays -> lastDaysText(date)
            is DateFilter.Range -> rangeText(date)
        },
        selected = date != null,
        options = DateOption.entries.toImmutableList(),
        onSelect = { option -> if (option == DateOption.CHOOSE) onChooseDates() else onDateChange(option.date) },
        optionToString = { option -> resources.getString(option.labelResId) },
    )
}

@Composable
private fun lastDaysText(date: DateFilter.LastDays): String {
    val option = DateOption.entries.firstOrNull { it.date == date }
    return if (option != null) {
        stringResource(option.labelResId)
    } else {
        stringResource(R.string.message_filter_date_last_days, date.days)
    }
}

@Composable
private fun rangeText(range: DateFilter.Range): String {
    val context = LocalContext.current
    val start = range.first.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    val end = range.last.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    return DateUtils.formatDateRange(
        context,
        start,
        end,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH,
    )
}

@Composable
private fun SizeFilterButton(size: SizeFilter?, onSizeChange: (SizeFilter?) -> Unit) {
    val resources = LocalResources.current
    MenuButton(
        text = size?.let { stringResource(R.string.message_filter_size_over, it.megabytes) }
            ?: stringResource(R.string.message_filter_size),
        selected = size != null,
        options = (listOf(null) + SizeFilter.entries).toImmutableList(),
        onSelect = onSizeChange,
        optionToString = { option ->
            option?.let { resources.getString(R.string.message_filter_size_over, it.megabytes) }
                ?: resources.getString(R.string.message_filter_size_any)
        },
    )
}

@Composable
private fun <T> MenuButton(
    text: String,
    selected: Boolean,
    options: ImmutableList<T>,
    onSelect: (T) -> Unit,
    optionToString: (T) -> String,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    DropdownMenuBox(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        options = options,
        onItemSelected = { option ->
            isExpanded = false
            onSelect(option)
        },
        optionToString = optionToString,
    ) {
        ChipFilter(
            text = text,
            selected = selected,
            onClick = { isExpanded = true },
            trailingIcon = Icons.Outlined.ExpandMore,
        )
    }
}
