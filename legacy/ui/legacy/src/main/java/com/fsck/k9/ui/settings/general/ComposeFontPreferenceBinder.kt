package com.fsck.k9.ui.settings.general

import android.content.res.Resources
import androidx.preference.ListPreference
import com.fsck.k9.ui.R
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont

/**
 * Lets the user choose the font and size of new messages.
 */
internal class ComposeFontPreferenceBinder(private val resources: Resources) {
    fun bindFont(preference: ListPreference) {
        preference.entries = arrayOf(notSetText) + TextFont.entries.map { it.displayName }
        preference.entryValues = arrayOf("") + TextFont.entries.map { it.name }
    }

    fun bindSize(preference: ListPreference) {
        // Imported settings can contain any size.
        val currentSize = preference.value.orEmpty().toIntOrNull()?.takeIf { it > 0 }
        val sizes = (DefaultTextStyle.SIZES + listOfNotNull(currentSize)).distinct().sorted()
        preference.entries = arrayOf(notSetText) + sizes.map { it.toString() }
        preference.entryValues = arrayOf("0") + sizes.map { it.toString() }
    }

    private val notSetText: String get() = resources.getString(R.string.general_settings_compose_font_not_set)
}
