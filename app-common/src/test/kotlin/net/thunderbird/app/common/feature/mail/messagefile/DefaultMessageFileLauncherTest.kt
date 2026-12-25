package net.thunderbird.app.common.feature.mail.messagefile

import androidx.core.net.toUri
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import net.thunderbird.core.android.testing.RobolectricTest
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class DefaultMessageFileLauncherTest : RobolectricTest() {
    private val testSubject = DefaultMessageFileLauncher(RuntimeEnvironment.getApplication())

    @Test
    fun `files with emails should be detected`() {
        assertThat(testSubject.isMessageFile("Email.eml", "application/octet-stream")).isTrue()
        assertThat(testSubject.isMessageFile("Email.MSG", null)).isTrue()
        assertThat(testSubject.isMessageFile("Re: Meeting at 10.30", "message/rfc822")).isTrue()
        assertThat(testSubject.isMessageFile(null, "Application/vnd.ms-outlook")).isTrue()
    }

    @Test
    fun `other files should not be detected`() {
        assertThat(testSubject.isMessageFile("backup.pst", "application/vnd.ms-outlook")).isFalse()
        assertThat(testSubject.isMessageFile("document.pdf", "application/pdf")).isFalse()
        assertThat(testSubject.isMessageFile("eml", "text/plain")).isFalse()
        assertThat(testSubject.isMessageFile(null, null)).isFalse()
    }

    @Test
    fun `Intent should contain the file`() {
        val uri = "content://file/1".toUri()

        assertThat(testSubject.createIntent(uri).data).isEqualTo(uri)
    }
}
