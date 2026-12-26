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
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.testing.TestClock
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
import net.thunderbird.feature.mail.message.export.DefaultMessageFileNameSuggester
import org.junit.Test

private val ACCOUNT_1 = AccountIdFactory.create()
private val ACCOUNT_2 = AccountIdFactory.create()
private val DATE = Instant.parse("2026-12-24T18:30:00Z")
private val NOW = Instant.parse("2027-02-03T12:00:00Z")
private val FOLDER = SaveLocation.Folder(Uri.parse("content://documents.example/tree/root"))
private val FILE_URI = Uri.parse("content://documents.example/document/file")

class EmlExporterTest {
    private val fileSaver = FakeFileSaver()
    private val messageExporter = FakeMessageExporter()
    private var downloadCount = 0

    @Test
    fun `should save an email with its date and subject as the name`() = runTest {
        val message = createMessage("1", subject = "Hello World")
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        val result = testSubject.export(message.reference, FOLDER)

        assertThat(result)
            .isEqualTo(EmlExportResult(savedCount = 1, savedFileName = "2026-12-24_18-30_hello-world.eml"))
        assertThat(messageExporter.sources).containsExactly(message.contentUri)
    }

    @Test
    fun `should use the current date if an email has none`() = runTest {
        val message = createMessage("1").copy(date = null)
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        val fileName = testSubject.suggestFileName(message.reference)

        assertThat(fileName.orEmpty().startsWith("2027-02-0")).isTrue()
    }

    @Test
    fun `should report if an email can't be saved`() = runTest {
        val message = createMessage("1")
        messageExporter.failingSources += message.contentUri
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        assertThat(testSubject.export(message.reference, FOLDER)).isEqualTo(EmlExportResult(failedCount = 1))
    }

    @Test
    fun `should report if the folder is not available`() = runTest {
        val message = createMessage("1")
        fileSaver.isFolderAvailable = false
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        assertThat(testSubject.isAvailable(FOLDER)).isFalse()
        assertThat(testSubject.export(message.reference, FOLDER)).isEqualTo(EmlExportResult(failedCount = 1))
    }

    @Test
    fun `should find each email of a conversation once and keep missing emails`() = runTest {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        val otherMessage = createMessage("3")
        val deletedMessage = createMessage("4")
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message1, message2), listOf(otherMessage)))

        // Act
        val references = testSubject.findThreadMessages(
            listOf(message2, deletedMessage, message1, otherMessage).map { it.reference },
        )

        // Assert
        assertThat(references).containsExactly(
            message1.reference,
            message2.reference,
            deletedMessage.reference,
            otherMessage.reference,
        )
    }

    @Test
    fun `should download missing parts of incomplete emails`() = runTest {
        // Arrange
        val message1 = createMessage("1", isIncomplete = true)
        val message2 = createMessage("2")
        val message3 = createMessage("3", accountId = ACCOUNT_2, isIncomplete = true)
        val messageSource = FakeEmlMessageSource(listOf(message1), listOf(message2), listOf(message3))
        val completionSource = FakeMessageCompletionSource(messageSource::setCompleted)
        val testSubject = createTestSubject(messageSource, completionSource)

        // Act
        testSubject.download(message1, message2, message3)
        val result = testSubject.export(message1.reference, FOLDER)

        // Assert
        assertThat(completionSource.requests).containsExactly(
            MessagesInFolder(message1.reference.folderId, listOf("1")),
            MessagesInFolder(message3.reference.folderId, listOf("3")),
        )
        assertThat(downloadCount).isEqualTo(1)
        assertThat(result.incompleteCount).isEqualTo(0)
    }

    @Test
    fun `should not connect to the server if nothing is missing`() = runTest {
        val message = createMessage("1")
        val messageSource = FakeEmlMessageSource(listOf(message))
        val completionSource = FakeMessageCompletionSource(messageSource::setCompleted)

        createTestSubject(messageSource, completionSource).download(message)

        assertThat(completionSource.requests).isEmpty()
        assertThat(downloadCount).isEqualTo(0)
    }

    @Test
    fun `should export an incomplete email if there is no connection`() = runTest {
        // Arrange
        val message = createMessage("1", isIncomplete = true)
        val messageSource = FakeEmlMessageSource(listOf(message))
        val completionSource = FakeMessageCompletionSource(messageSource::setCompleted)
        completionSource.exception = MailDownloadException.ConnectionFailed(cause = null)
        val testSubject = createTestSubject(messageSource, completionSource)

        // Act
        testSubject.download(message)
        val result = testSubject.export(message.reference, FOLDER)

        // Assert
        assertThat(result.copy(savedFileName = null)).isEqualTo(EmlExportResult(savedCount = 1, incompleteCount = 1))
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
        testSubject.download(message)

        // Assert
        assertThat(testSubject.export(message.reference, FOLDER).incompleteCount).isEqualTo(1)
    }

    @Test
    fun `should write an email to a chosen file`() = runTest {
        val message = createMessage("1")
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        val result = testSubject.exportTo(FILE_URI, message.reference)

        assertThat(result).isEqualTo(EmlExportResult(savedCount = 1))
        assertThat(messageExporter.destinations).containsExactly(FILE_URI)
    }

    @Test
    fun `should report a problem with a chosen file`() = runTest {
        val message = createMessage("1")
        messageExporter.exception = FileNotFoundException()
        val testSubject = createTestSubject(FakeEmlMessageSource(listOf(message)))

        assertThat(testSubject.exportTo(FILE_URI, message.reference)).isEqualTo(EmlExportResult(failedCount = 1))
    }

    @Test
    fun `should not write anything if the email no longer exists`() = runTest {
        val reference = createMessage("1").reference
        val testSubject = createTestSubject(FakeEmlMessageSource())

        assertThat(testSubject.export(reference, FOLDER)).isEqualTo(EmlExportResult(failedCount = 1))
        assertThat(testSubject.exportTo(FILE_URI, reference)).isEqualTo(EmlExportResult(failedCount = 1))
        assertThat(testSubject.suggestFileName(reference)).isNull()
        assertThat(messageExporter.sources).isEmpty()
    }

    @Test
    fun `should only keep the name of a single file`() {
        val file1 = EmlExportResult(savedCount = 1, savedFileName = "1.eml")
        val file2 = EmlExportResult(savedCount = 1, incompleteCount = 1, savedFileName = "2.eml")

        assertThat(EmlExportResult() + file1).isEqualTo(file1)
        assertThat(file1 + file2).isEqualTo(EmlExportResult(savedCount = 2, incompleteCount = 1))
    }

    private suspend fun EmlExporter.download(vararg messages: EmlMessage) {
        download(messages.map { it.reference }) { downloadCount++ }
    }

    private fun createTestSubject(
        messageSource: FakeEmlMessageSource,
        completionSource: FakeMessageCompletionSource = FakeMessageCompletionSource(messageSource::setCompleted),
    ) = EmlExporter(
        messageSource = messageSource,
        messageCompletionSource = completionSource,
        messageExporter = messageExporter,
        fileNameSuggester = DefaultMessageFileNameSuggester(),
        fileSaver = fileSaver,
        clock = TestClock(NOW),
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
