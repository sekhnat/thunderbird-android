package com.fsck.k9.ui.settings.general

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import kotlin.test.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SendDelayPreferenceBinderTest {
    private val testSubject = SendDelayPreferenceBinder(RuntimeEnvironment.getApplication().resources)

    @Test
    fun `should offer up to 30 minutes`() {
        val delays = testSubject.getDelays(currentDelay = 10).map { testSubject.getText(it) }

        assertThat(delays).containsExactly(
            "Off",
            "5 seconds",
            "10 seconds",
            "20 seconds",
            "30 seconds",
            "1 minute",
            "2 minutes",
            "5 minutes",
            "10 minutes",
            "15 minutes",
            "30 minutes",
        )
    }

    @Test
    fun `should offer an imported value`() {
        val delays = testSubject.getDelays(currentDelay = 90)

        assertThat(delays[6]).isEqualTo(90)
        assertThat(testSubject.getText(90)).isEqualTo("90 seconds")
    }
}
