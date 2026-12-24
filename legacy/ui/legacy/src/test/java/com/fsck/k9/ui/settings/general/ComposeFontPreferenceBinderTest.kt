package com.fsck.k9.ui.settings.general

import androidx.preference.ListPreference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ComposeFontPreferenceBinderTest {
    private val context = RuntimeEnvironment.getApplication()
    private val testSubject = ComposeFontPreferenceBinder(context.resources)

    @Test
    fun `bindFont should offer all fonts and to not set one`() {
        // Arrange
        val preference = ListPreference(context)

        // Act
        testSubject.bindFont(preference)

        // Assert
        assertThat(preference.entries.toList()).containsExactly(
            "Not set",
            "Arial",
            "Calibri",
            "Courier New",
            "Georgia",
            "Times New Roman",
            "Verdana",
        )
        assertThat(preference.entryValues.first()).isEqualTo("")
    }

    @Test
    fun `bindSize should include an imported size`() {
        // Arrange
        val preference = ListPreference(context).apply {
            entryValues = arrayOf("13")
            value = "13"
        }

        // Act
        testSubject.bindSize(preference)

        // Assert
        assertThat(preference.entryValues.toList())
            .containsExactly("0", "8", "9", "10", "11", "12", "13", "14", "16", "18", "20", "24", "28", "36")
    }
}
