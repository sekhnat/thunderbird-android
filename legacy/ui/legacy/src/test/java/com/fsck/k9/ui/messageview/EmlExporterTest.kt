package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.eygraber.uri.Uri
import java.io.FileNotFoundException
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.core.testing.TestClock
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
import net.thunderbird.feature.mail.message.export.DefaultMessageFileNameSuggester
import net.thunderbird.feature.mail.message.export.MessageExportError
import net.thunderbird.feature.mail.message.export.MessageExportResult
import net.thunderbird.feature.mail.message.export.MessageExporter
import org.junit.Test

private val ACCOUNT_ID = AccountIdFactory.create()
private val DATE = Instant.parse("2026-12-24T18:30:00Z")
private val FOLDER = SaveLocation.Folder(Uri.parse("content://documents.example/tree/root"))
private val FILE_URI = Uri.parse("content://documents.example/document/file")

class EmlExporterTest {
    private val fileSaver = FakeFileSaver()
    private val messageExporter = FakeMessageExporter()
    private val message = createMessage("1")
    private val testSubject = createTestSubject(message)

    @Test
    fun `should save an email with its date and subject as the name`() = runTest {
        val outcome = testSubject.export(message.reference, FOLDER)

        assertThat(outcome).isEqualTo(Outcome.Success(SavedFile("2026-12-24_18-30_hello-world.eml")))
        assertThat(messageExporter.sources).containsExactly(message.contentUri)
    }

    @Test
    fun `should report if an email can't be saved`() = runTest {
        messageExporter.failingSources += message.contentUri

        val outcome = testSubject.export(message.reference, FOLDER)

        assertThat(outcome).isEqualTo(Outcome.Failure(FileSaveError.WriteFailed))
    }

    @Test
    fun `should report if the folder is not available`() = runTest {
        assertThat(testSubject.isAvailable(FOLDER)).isTrue()

        fileSaver.isFolderAvailable = false

        assertThat(testSubject.isAvailable(FOLDER)).isFalse()
    }

    @Test
    fun `should write an email to a chosen file`() = runTest {
        val isSuccess = testSubject.exportTo(FILE_URI, message.reference)

        assertThat(isSuccess).isTrue()
        assertThat(messageExporter.destinations).containsExactly(FILE_URI)
    }

    @Test
    fun `should report a problem with a chosen file`() = runTest {
        messageExporter.exception = FileNotFoundException()

        assertThat(testSubject.exportTo(FILE_URI, message.reference)).isFalse()
    }

    @Test
    fun `should not write anything if the email no longer exists`() = runTest {
        val deletedMessage = createMessage("2")

        assertThat(testSubject.suggestFileName(deletedMessage.reference)).isNull()
        assertThat(testSubject.exportTo(FILE_URI, deletedMessage.reference)).isFalse()
        assertThat(messageExporter.sources).isEmpty()
    }

    private fun createTestSubject(vararg messages: EmlMessage) = EmlExporter(
        messageSource = FakeEmlMessageSource(*messages),
        messageExporter = messageExporter,
        fileNameSuggester = DefaultMessageFileNameSuggester(),
        fileSaver = fileSaver,
        clock = TestClock(DATE),
        logger = TestLogger(),
    )

    private fun createMessage(uid: String) = EmlMessage(
        reference = MessageReference(ACCOUNT_ID, LegacyFolderIdFactory.of(ACCOUNT_ID.value, 1), uid),
        contentUri = Uri.parse("content://messages/$uid"),
        subject = "Hello World",
        date = DATE,
    )
}

private class FakeMessageExporter : MessageExporter {
    val sources = mutableListOf<Uri>()
    val destinations = mutableListOf<Uri>()
    val failingSources = mutableSetOf<Uri>()
    var exception: Exception? = null

    override suspend fun export(sourceUri: Uri, destinationUri: Uri): MessageExportResult {
        exception?.let { throw it }
        sources += sourceUri
        destinations += destinationUri
        return if (sourceUri in failingSources) {
            Outcome.Failure(MessageExportError.Io())
        } else {
            Outcome.Success(Unit)
        }
    }
}
