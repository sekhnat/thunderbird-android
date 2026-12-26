package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsOnly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.eygraber.uri.Uri
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.testing.TestClock
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
import net.thunderbird.feature.mail.message.export.DefaultMessageFileNameSuggester
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val ACCOUNT_ID = AccountIdFactory.create()
private val DATE = Instant.parse("2026-12-24T18:30:00Z")
private const val FOLDER_URI = "content://documents.example/tree/root"
private val FOLDER = SaveLocation.Folder(Uri.parse(FOLDER_URI))

class EmlExportManagerTest : RobolectricTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val messages = (1..4).map { createMessage(it.toString()) }
    private val references = messages.map { it.reference }
    private val messageExporter = FakeMessageExporter()
    private val fileSaver = FakeFileSaver()
    private val scheduler = FakeEmlExportScheduler()
    private val folderAccess = FakeFolderAccess()
    private val states = mutableListOf<EmlExportState>()

    // The fourth email is a reply to the third one.
    private val messageSource = FakeEmlMessageSource(listOf(messages[0]), listOf(messages[1]), messages.drop(2))

    private val directory: File get() = File(temporaryFolder.root, "exports")
    private val store by lazy { FileEmlExportStore(directory, TestLogger()) }
    private val testSubject by lazy { createTestSubject() }

    @Test
    fun `should export all emails and forget the export`() = runTest {
        // Arrange
        testSubject.start(references, isThreads = false, FOLDER)

        // Act
        val finishedExport = testSubject.run(scheduler.id, states::add)

        // Assert
        assertThat(finishedExport?.result).isEqualTo(EmlExportResult(savedCount = 4))
        assertThat(finishedExport?.location).isEqualTo(FOLDER)
        assertThat(states.map { it.result.processedCount }).containsExactly(0, 1, 2, 3, 4)
        assertThat(directory.list().orEmpty().toList()).isEmpty()
        assertThat(folderAccess.folderUris).isEmpty()
        assertThat(testSubject.run(scheduler.id) {}).isNull()
    }

    @Test
    fun `should export all emails of selected conversations`() = runTest {
        testSubject.start(listOf(references[0], references[3]), isThreads = true, SaveLocation.Downloads)

        val finishedExport = testSubject.run(scheduler.id, states::add)

        assertThat(finishedExport?.result?.savedCount).isEqualTo(3)
        assertThat(finishedExport?.location).isEqualTo(SaveLocation.Downloads)
        assertThat(states.first().totalCount).isEqualTo(3)
    }

    @Test
    fun `should continue with the remaining emails if the app was closed`() = runTest {
        // Arrange
        testSubject.start(listOf(references[0], references[1], references[3]), isThreads = true, FOLDER)
        runCatching {
            testSubject.run(scheduler.id) { if (it.result.processedCount == 2) throw CancellationException() }
        }
        messageExporter.sources.clear()

        // Act
        val finishedExport = createTestSubject().run(scheduler.id, states::add)

        // Assert
        assertThat(finishedExport?.result).isEqualTo(EmlExportResult(savedCount = 4))
        assertThat(messageExporter.sources).containsExactly(messages[2].contentUri, messages[3].contentUri)
        assertThat(states.first()).isEqualTo(EmlExportState(EmlExportResult(savedCount = 2), totalCount = 4))
    }

    @Test
    fun `should remember an email that was exported while the job was stopped`() = runTest {
        // Arrange
        testSubject.start(references, isThreads = false, FOLDER)
        val isExporting = CompletableDeferred<Unit>()
        val canContinue = CompletableDeferred<Unit>()
        messageExporter.onExport = {
            isExporting.complete(Unit)
            canContinue.await()
        }
        val job = launch { testSubject.run(scheduler.id) {} }
        isExporting.await()

        // Act
        job.cancel()
        canContinue.complete(Unit)
        job.join()

        // Assert
        assertThat(store.loadProgress(scheduler.id).result.savedCount).isEqualTo(1)
        assertThat(messageExporter.sources).containsExactly(messages[0].contentUri)
    }

    @Test
    fun `should skip an email if the app was closed too often while exporting it`() = runTest {
        // Arrange
        testSubject.start(references, isThreads = false, FOLDER)
        store.saveProgress(scheduler.id, EmlExportProgress(EmlExportResult(savedCount = 1), MAX_ATTEMPTS))

        // Act
        val finishedExport = testSubject.run(scheduler.id) {}

        // Assert
        assertThat(finishedExport?.result).isEqualTo(EmlExportResult(savedCount = 3, failedCount = 1))
        assertThat(messageExporter.sources).containsExactly(messages[2].contentUri, messages[3].contentUri)
    }

    @Test
    fun `should continue if an email can't be exported`() = runTest {
        testSubject.start(references, isThreads = false, FOLDER)
        messageExporter.failingSources += messages[1].contentUri

        val finishedExport = testSubject.run(scheduler.id) {}

        assertThat(finishedExport?.result).isEqualTo(EmlExportResult(savedCount = 3, failedCount = 1))
    }

    @Test
    fun `should count emails as failed if there is an unexpected error`() = runTest {
        testSubject.start(references, isThreads = false, FOLDER)
        messageExporter.exception = IllegalStateException()

        val finishedExport = testSubject.run(scheduler.id) {}

        assertThat(finishedExport?.result).isEqualTo(EmlExportResult(failedCount = 4))
    }

    @Test
    fun `should not run after the export was canceled`() = runTest {
        // Arrange
        testSubject.start(references, isThreads = false, FOLDER)

        // Act
        testSubject.cancel(scheduler.id)

        // Assert
        assertThat(scheduler.canceledIds).containsExactly(scheduler.id)
        assertThat(testSubject.run(scheduler.id) {}).isNull()
        assertThat(messageExporter.sources).isEmpty()
        assertThat(folderAccess.folderUris).isEmpty()
    }

    @Test
    fun `should not remember the progress of a canceled export`() = runTest {
        testSubject.start(references, isThreads = false, FOLDER)
        testSubject.cancel(scheduler.id)

        store.saveProgress(scheduler.id, EmlExportProgress(EmlExportResult(savedCount = 1)))

        assertThat(directory.list().orEmpty().toList()).isEmpty()
    }

    @Test
    fun `should keep access to a folder while another export uses it`() = runTest {
        // Arrange
        testSubject.start(references.take(1), isThreads = false, FOLDER)
        val firstId = scheduler.id
        testSubject.start(references.drop(1), isThreads = false, FOLDER)

        // Act
        testSubject.run(firstId) {}

        // Assert
        assertThat(scheduler.scheduledIds).hasSize(2)
        assertThat(folderAccess.folderUris).containsOnly(FOLDER_URI)
    }

    private fun createTestSubject() = EmlExportManager(
        exporter = EmlExporter(
            messageSource = messageSource,
            messageCompletionSource = FakeMessageCompletionSource(onCompleted = {}),
            messageExporter = messageExporter,
            fileNameSuggester = DefaultMessageFileNameSuggester(),
            fileSaver = fileSaver,
            clock = TestClock(DATE),
            logger = TestLogger(),
        ),
        store = store,
        scheduler = scheduler,
        folderAccess = folderAccess,
        logger = TestLogger(),
    )

    private fun createMessage(uid: String) = EmlMessage(
        reference = MessageReference(ACCOUNT_ID, LegacyFolderIdFactory.of(ACCOUNT_ID.value, 1), uid),
        contentUri = Uri.parse("content://messages/$uid"),
        subject = "Email $uid",
        date = DATE,
        isIncomplete = false,
    )
}

private class FakeEmlExportScheduler : EmlExportScheduler {
    val scheduledIds = mutableListOf<String>()
    val canceledIds = mutableListOf<String>()
    val id: String get() = scheduledIds.last()

    override fun schedule(id: String) {
        scheduledIds += id
    }

    override fun cancel(id: String) {
        canceledIds += id
    }
}

private class FakeFolderAccess : FolderAccess {
    val folderUris = mutableSetOf<String>()

    override fun keep(folderUri: String) {
        folderUris += folderUri
    }

    override fun release(folderUri: String) {
        folderUris -= folderUri
    }
}
