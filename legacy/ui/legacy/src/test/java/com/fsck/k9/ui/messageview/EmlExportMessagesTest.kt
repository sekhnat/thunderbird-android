package com.fsck.k9.ui.messageview

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.coroutines.test.runTest
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.featureflag.FeatureFlagProvider
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.core.featureflag.keys.GeneratedFeatureFlagKey
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import org.junit.Test

class EmlExportMessagesTest : RobolectricTest() {
    private val resources: Resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val testSubject = EmlExportMessages(resources, SaveResultMessages(resources, FakeFileSaver()))

    @Test
    fun `should show the name of a single file`() = runTest {
        val result = EmlExportResult(SaveAllResult(savedCount = 1), SavedFile("mail.eml"))

        assertThat(testSubject.getSummary(result, SaveLocation.Downloads)).isEqualTo("Saved to Downloads: mail.eml")
    }

    @Test
    fun `should show how many emails were saved, incomplete and failed`() = runTest {
        val result = EmlExportResult(SaveAllResult(savedCount = 5, failedCount = 1), incompleteCount = 2)

        assertThat(testSubject.getSummary(result, SaveLocation.Downloads)).isEqualTo(
            "5 files saved to Downloads\n" +
                "1 file couldn't be saved\n" +
                "2 emails are incomplete, because missing parts couldn't be downloaded",
        )
    }

    @Test
    fun `should only show problems for a chosen file`() {
        val saved = EmlExportResult(SaveAllResult(savedCount = 1))
        val incomplete = saved.copy(incompleteCount = 1)
        val failed = EmlExportResult(SaveAllResult(failedCount = 1))

        assertThat(testSubject.getProblems(saved)).isNull()
        assertThat(testSubject.getProblems(incomplete))
            .isEqualTo("1 email is incomplete, because missing parts couldn't be downloaded")
        assertThat(testSubject.getProblems(failed)).isEqualTo("1 file couldn't be saved")
    }

    @Test
    fun `should only be available if the feature flag is enabled`() {
        assertThat(createFeatureFlagProvider(FeatureFlagResult.Enabled).isEmlExportEnabled()).isTrue()
        assertThat(createFeatureFlagProvider(FeatureFlagResult.Disabled).isEmlExportEnabled()).isFalse()
    }

    private fun createFeatureFlagProvider(result: FeatureFlagResult) = FeatureFlagProvider { key ->
        if (key == GeneratedFeatureFlagKey.MESSAGE_VIEW_ACTION_EXPORT_EML) result else FeatureFlagResult.Unavailable
    }
}
