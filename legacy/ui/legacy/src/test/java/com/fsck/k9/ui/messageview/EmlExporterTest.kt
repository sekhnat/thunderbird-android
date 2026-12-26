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
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.core.testing.TestClock
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
import net.thunderbird.feature.mail.message.export.DefaultMessageFileNameSuggester
import net.thunderbird.feature.mail.message.export.MessageExportError
import net.thunderbird.feature.mail.message.export.MessageExportResult
import net.thunderbird.feature.mail.message.export.MessageExporter
import org.junit.Test

private val ACCOUNT_1 = AccountIdFactory.create()
private val ACCOUNT_2 = AccountIdFactory.create()
private val DATE = Instant.parse("2026-12-24T18:30:00Z")
private val FOLDER = SaveLocation.Folder(Uri.parse("content://documents.example/tree/root"))
private val FILE_URI = Uri.parse("content://documents.example/document/file")

class EmlExporterTest {
    private val fileSaver = FakeFileSaver()
    private val messageExporter = FakeMessageExporter()
    private var downloadMessageCount = 0

    @Test
    fun `should save each email in its own file`() = runTest {
        // Arrange
        val message1 = createMessage("1", subject = "Hello World")
        val message2 = createMessage("2", subject = "", accountId = ACCOUNT_2)
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message1), listOf(message2)))

        // Act
        val result = testSubject.export(message1, message2)

        // Assert
        assertThat(result).isEqualTo(EmlExportResult(SaveAllResult(savedCount = 2)))
        assertThat(fileSaver.fileNames)
            .containsExactly("2026-12-24_18-30_hello-world.eml", "2026-12-24_18-30_message.eml")
        assertThat(messageExporter.sources).containsExactly(message1.contentUri, message2.contentUri)
        assertThat(downloadMessageCount).isEqualTo(0)
    }

    @Test
    fun `should return the name of a single file`() = runTest {
        // Arrange
        val message = createMessage("1", subject = "Invoice")
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        // Act
        val result = testSubject.export(message)

        // Assert
        assertThat(result.savedFile).isEqualTo(SavedFile("2026-12-24_18-30_invoice.eml"))
    }

    @Test
    fun `should use the current time if an email has no date`() = runTest {
        // Arrange
        val message = createMessage("1", subject = "Hi").copy(date = null)
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        // Act
        val name = testSubject.suggestFileName(message.reference)

        // Assert
        assertThat(name?.startsWith("2026-12-2") == true && name.endsWith("_hi.eml")).isTrue()
    }

    @Test
    fun `should export all emails of a conversation once`() = runTest {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message1, message2)))

        // Act
        val result = testSubject.export(message1, message2, message1, isThreads = true)

        // Assert
        assertThat(result.files).isEqualTo(SaveAllResult(savedCount = 2))
        assertThat(messageExporter.sources).containsExactly(message1.contentUri, message2.contentUri)
    }

    @Test
    fun `should only export the selected email if the list doesn't show conversations`() = runTest {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message1, message2)))

        // Act
        testSubject.export(message2)

        // Assert
        assertThat(messageExporter.sources).containsExactly(message2.contentUri)
    }

    @Test
    fun `should continue if an email can't be exported or no longer exists`() = runTest {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        val deletedMessage = createMessage("3")
        messageExporter.failingSources += message1.contentUri
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message1), listOf(message2)))

        // Act
        val result = testSubject.export(message1, deletedMessage, message2)

        // Assert
        assertThat(result.files).isEqualTo(SaveAllResult(savedCount = 1, failedCount = 2))
    }

    @Test
    fun `should count all emails as failed if no file can be created`() = runTest {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        fileSaver.isFolderAvailable = false
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message1), listOf(message2)))

        // Act
        val result = testSubject.export(message1, message2)

        // Assert
        assertThat(result.files).isEqualTo(SaveAllResult(failedCount = 2))
        assertThat(testSubject.isAvailable(FOLDER)).isFalse()
    }

    @Test
    fun `should download missing parts before the export`() = runTest {
        // Arrange
        val message1 = createMessage("1", isIncomplete = true)
        val message2 = createMessage("2")
        val message3 = createMessage("3", accountId = ACCOUNT_2, isIncomplete = true)
        val messageSource = FakeEmlMessageSource(listOf(message1), listOf(message2), listOf(message3))
        val completionSource = FakeMessageCompletionSource(messageSource::setCompleted)
        val testSubject = createTestSubject(messageSource, completionSource)

        // Act
        val result = testSubject.export(message1, message2, message3)

        // Assert
        assertThat(result).isEqualTo(EmlExportResult(SaveAllResult(savedCount = 3)))
        assertThat(completionSource.requests).containsExactly(
            MessagesInFolder(message1.reference.folderId, listOf("1")),
            MessagesInFolder(message3.reference.folderId, listOf("3")),
        )
        assertThat(downloadMessageCount).isEqualTo(1)
    }

    @Test
    fun `should export incomplete emails if there is no connection`() = runTest {
        // Arrange
        val message1 = createMessage("1", isIncomplete = true)
        val message2 = createMessage("2")
        val messageSource = FakeEmlMessageSource(listOf(message1), listOf(message2))
        val completionSource = FakeMessageCompletionSource(messageSource::setCompleted)
        completionSource.exception = MailDownloadException.ConnectionFailed(cause = null)
        val testSubject = createTestSubject(messageSource, completionSource)

        // Act
        val result = testSubject.export(message1, message2)

        // Assert
        assertThat(result).isEqualTo(EmlExportResult(SaveAllResult(savedCount = 2), incompleteCount = 1))
    }

    @Test
    fun `should not download missing parts if there is not enough storage`() = runTest {
        // Arrange
        val message = createMessage("1", isIncomplete = true)
        val messageSource = FakeEmlMessageSource(listOf(message))
        val completionSource = FakeMessageCompletionSource(messageSource::setCompleted)
        completionSource.freeBytes = MIN_FREE_SPACE - 1
        val testSubject = createTestSubject(messageSource, completionSource)

        // Act
        val result = testSubject.export(message)

        // Assert
        assertThat(result.incompleteCount).isEqualTo(1)
    }

    @Test
    fun `should write an email to a chosen file`() = runTest {
        // Arrange
        val message = createMessage("1", isIncomplete = true)
        val messageSource = FakeEmlMessageSource(listOf(message))
        val testSubject = createTestSubject(messageSource)

        // Act
        val result = testSubject.exportTo(FILE_URI, message.reference) { downloadMessageCount++ }

        // Assert
        assertThat(result).isEqualTo(EmlExportResult(SaveAllResult(savedCount = 1)))
        assertThat(messageExporter.destinations).containsExactly(FILE_URI)
        assertThat(downloadMessageCount).isEqualTo(1)
    }

    @Test
    fun `should report a problem with a chosen file`() = runTest {
        // Arrange
        val message = createMessage("1")
        messageExporter.exception = FileNotFoundException()
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        // Act
        val result = testSubject.exportTo(FILE_URI, message.reference) {}

        // Assert
        assertThat(result).isEqualTo(EmlExportResult(SaveAllResult(failedCount = 1)))
    }

    @Test
    fun `should not write to a chosen file if the email no longer exists`() = runTest {
        // Arrange
        val message = createMessage("1")
        val testSubject = createTestSubject(FakeEmlMessageSource())

        // Act
        val result = testSubject.exportTo(FILE_URI, message.reference) {}

        // Assert
        assertThat(result.files).isEqualTo(SaveAllResult(failedCount = 1))
        assertThat(messageExporter.sources).isEmpty()
        assertThat(testSubject.suggestFileName(message.reference)).isNull()
    }

    private suspend fun EmlExporter.export(vararg messages: EmlMessage, isThreads: Boolean = false) = export(
        references = messages.map { it.reference },
        isThreads = isThreads,
        location = FOLDER,
        onDownload = { downloadMessageCount++ },
    )

    private fun createTestSubject(
        messageSource: FakeEmlMessageSource,
        completionSource: FakeMessageCompletionSource = FakeMessageCompletionSource(messageSource::setCompleted),
    ) = EmlExporter(
        messageSource = messageSource,
        messageCompletionSource = completionSource,
        messageExporter = messageExporter,
        fileNameSuggester = DefaultMessageFileNameSuggester(),
        fileSaver = fileSaver,
        clock = TestClock(DATE),
        logger = TestLogger(),
    )

    private fun createMessage(
        uid: String,
        subject: String = "Subject",
        accountId: AccountId = ACCOUNT_1,
        isIncomplete: Boolean = false,
    ) = EmlMessage(
        reference = MessageReference(accountId, LegacyFolderIdFactory.of(accountId.value, 1), uid),
        contentUri = Uri.parse("content://messages/$uid"),
        subject = subject,
        date = DATE,
        isIncomplete = isIncomplete,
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
