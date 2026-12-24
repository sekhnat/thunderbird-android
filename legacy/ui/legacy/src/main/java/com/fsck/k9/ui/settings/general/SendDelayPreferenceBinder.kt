package com.fsck.k9.ui.settings.general

import android.content.res.Resources
import androidx.preference.ListPreference
import androidx.preference.Preference
import com.fsck.k9.ui.R

private const val SECONDS_PER_MINUTE = 60

@Suppress("MagicNumber")
private val DELAYS_IN_SECONDS = listOf(0, 5, 10, 20, 30, 60, 120, 300, 600, 900, 1800)

/**
 * Lets the user choose how long messages wait before they are sent.
 */
internal class SendDelayPreferenceBinder(private val resources: Resources) {
    fun bind(preference: ListPreference) {
        val delays = getDelays(currentDelay = preference.value.orEmpty().toIntOrNull())
        preference.entries = delays.map { getText(it) }.toTypedArray()
        preference.entryValues = delays.map { it.toString() }.toTypedArray()
        preference.summaryProvider = Preference.SummaryProvider<ListPreference> { getSummary(it.value.toInt()) }
    }

    /**
     * Imported settings can contain any number of seconds.
     */
    fun getDelays(currentDelay: Int?): List<Int> = (DELAYS_IN_SECONDS + listOfNotNull(currentDelay)).distinct().sorted()

    fun getText(delay: Int): String = when {
        delay == 0 -> resources.getString(R.string.general_settings_send_delay_off)

        delay % SECONDS_PER_MINUTE == 0 -> {
            val minutes = delay / SECONDS_PER_MINUTE
            resources.getQuantityString(R.plurals.general_settings_send_delay_minutes, minutes, minutes)
        }

        else -> resources.getQuantityString(R.plurals.general_settings_send_delay_seconds, delay, delay)
    }

    private fun getSummary(delay: Int): String {
        val text = getText(delay)
        return if (delay == 0) text else resources.getString(R.string.general_settings_send_delay_summary, text)
    }
}
