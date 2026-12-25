package net.thunderbird.app.common.feature.mail.messagefile

import android.content.ContentResolver
import android.net.Uri
import androidx.core.net.toUri
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.io.ByteArrayInputStream
import java.io.IOException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.feature.mail.messagefile.MessageFileError
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private val URI: Uri = "content://files/1".toUri()

class MessageFileCopierTest : RobolectricTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val contentResolver: ContentResolver = RuntimeEnvironment.getApplication().contentResolver
    private val storage =
        MessageFileStorage(RuntimeEnvironment.getApplication(), TestScope(), UnconfinedTestDispatcher())
    private val testSubject = MessageFileCopier(contentResolver, storage, TestLogger(), maxSize = 20_000)

    @Test
    fun `file should be copied`() {
        val content = ByteArray(20_000) { it.toByte() }
        shadowOf(contentResolver).registerInputStream(URI, ByteArrayInputStream(content))
        val file = temporaryFolder.newFile()

        val result = testSubject.copy(URI, file)

        assertThat(result).isNull()
        assertThat(file.readBytes()).isEqualTo(content)
    }

    @Test
    fun `large files should be reported`() {
        shadowOf(contentResolver).registerInputStream(URI, ByteArrayInputStream(ByteArray(20_001)))

        val result = testSubject.copy(URI, temporaryFolder.newFile())

        assertThat(result).isEqualTo(MessageFileError.TOO_LARGE)
    }

    @Test
    fun `files that can't be opened should be reported`() {
        shadowOf(contentResolver).registerInputStreamSupplier(URI) { throw SecurityException() }
        val otherUri = "content://files/2".toUri()
        shadowOf(contentResolver).registerInputStreamSupplier(otherUri) { throw IOException() }

        assertThat(testSubject.copy(URI, temporaryFolder.newFile())).isEqualTo(MessageFileError.UNAVAILABLE)
        assertThat(testSubject.copy(otherUri, temporaryFolder.newFile())).isEqualTo(MessageFileError.UNAVAILABLE)
    }

    @Test
    fun `private files should not be opened`() {
        val privateFile = temporaryFolder.newFile().apply { writeText("private") }

        val result = testSubject.copy(Uri.fromFile(privateFile), temporaryFolder.newFile())

        assertThat(result).isEqualTo(MessageFileError.UNAVAILABLE)
    }

    @Test
    fun `cleaning up should keep the files of this process`() {
        val directory = storage.createDirectory("id")
        val oldDirectory = directory.resolve("../../old").apply { mkdirs() }

        storage.init()

        assertThat(directory.exists()).isTrue()
        assertThat(oldDirectory.exists()).isFalse()
    }
}
