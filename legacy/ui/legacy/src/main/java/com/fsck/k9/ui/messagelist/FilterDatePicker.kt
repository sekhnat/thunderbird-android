package com.fsck.k9.ui.messagelist

import androidx.core.util.Pair
import androidx.fragment.app.Fragment
import com.fsck.k9.ui.R
import com.google.android.material.datepicker.MaterialDatePicker
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import net.thunderbird.feature.search.legacy.filter.DateFilter

private const val TAG_DATE_PICKER = "filterDatePicker"

/**
 * Lets the user choose the first and the last day of the messages to show.
 */
internal class FilterDatePicker(
    private val fragment: Fragment,
    private val onDatesChosen: (DateFilter.Range) -> Unit,
) {
    /**
     * Has to be called when the fragment is created, because a dialog that was open is restored without its listener.
     */
    fun restore() {
        findDatePicker()?.addOnPositiveButtonClickListener(::onConfirmed)
    }

    fun show(current: DateFilter?) {
        if (findDatePicker() != null) return

        val datePicker = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(R.string.message_filter_date_choose_title)
            .apply {
                if (current is DateFilter.Range) {
                    setSelection(Pair(current.first.toPickerMillis(), current.last.toPickerMillis()))
                }
            }
            .build()
        datePicker.addOnPositiveButtonClickListener(::onConfirmed)
        datePicker.show(fragment.childFragmentManager, TAG_DATE_PICKER)
    }

    @Suppress("UNCHECKED_CAST")
    private fun findDatePicker(): MaterialDatePicker<Pair<Long, Long>>? {
        return fragment.childFragmentManager.findFragmentByTag(TAG_DATE_PICKER) as? MaterialDatePicker<Pair<Long, Long>>
    }

    private fun onConfirmed(selection: Pair<Long, Long>) {
        onDatesChosen(DateFilter.Range(first = selection.first.toDate(), last = selection.second.toDate()))
    }

    /** The dialog always uses UTC, no matter what the time zone of the device is. */
    private fun LocalDate.toPickerMillis(): Long = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

    private fun Long.toDate(): LocalDate = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.UTC).date
}
