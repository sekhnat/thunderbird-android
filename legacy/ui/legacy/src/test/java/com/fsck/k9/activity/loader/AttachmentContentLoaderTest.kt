package com.fsck.k9.activity.loader

import android.net.Uri
import androidx.loader.content.Loader
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.fsck.k9.activity.misc.Attachment
import com.fsck.k9.message.Attachment.LoadingState
import java.io.File
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.testing.RobolectricTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AttachmentContentLoaderTest : RobolectricTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `file loaded in the background should be delivered when the screen is visible again`() {
        // Arrange
        val file = temporaryFolder.newFile().apply { writeText("content") }
        val testSubject = AttachmentContentLoader(
            ApplicationProvider.getApplicationContext(),
            createAttachment(file),
            TestLogger(),
        )
        val delivered = mutableListOf<Attachment?>()
        testSubject.registerListener(0, Loader.OnLoadCompleteListener { _, data -> delivered.add(data) })
        testSubject.loadInBackground()

        // Act
        testSubject.startLoading()

        // Assert
        val attachment = delivered.single()
        assertThat(attachment?.state).isEqualTo(LoadingState.COMPLETE)
        assertThat(attachment?.fileName?.let { File(it).readText() }).isEqualTo("content")
    }

    private fun createAttachment(file: File) = Attachment.createAttachment(
        uri = Uri.fromFile(file),
        loaderId = 1,
        contentType = "text/plain",
        allowMessageType = false,
        internalAttachment = true,
    ).deriveWithMetadataLoaded("text/plain", file.name, file.length())
}
