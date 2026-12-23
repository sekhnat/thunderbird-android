package net.thunderbird.feature.mail.outlookimport.internal

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImport.Status
import net.thunderbird.feature.mail.outlookimport.OutlookImportException
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener.Result

class DefaultOutlookImportManagerTest {
    private val source = FakeOutlookImportSource()
    private val store = InMemoryOutlookImportStore()
    private val scheduler = FakeOutlookImportScheduler()

    @Test
    fun `start should schedule the import`() = runTest {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.start(ACCOUNT_ID, IMPORT)

        // Assert
        assertThat(scheduler.events).containsExactly("schedule")
        assertThat(testSubject.getImport()).isEqualTo(IMPORT)
    }

    @Test
    fun `run should count results`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onImport = { _, listener ->
            listener.importFolder(1, Result.IMPORTED, Result.SKIPPED, Result.FAILED)
            listener.importFolder(2, Result.IMPORTED, Result.IMPORTED)
        }
        testSubject.start(ACCOUNT_ID, IMPORT)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isTrue()
        val outlookImport = testSubject.getImport()
        assertThat(outlookImport?.status).isEqualTo(Status.FINISHED)
        assertThat(outlookImport?.totalCount).isEqualTo(5)
        assertThat(outlookImport?.processedCount).isEqualTo(5)
        assertThat(outlookImport?.importedCount).isEqualTo(3)
        assertThat(outlookImport?.skippedCount).isEqualTo(1)
        assertThat(outlookImport?.failedCount).isEqualTo(1)
    }

    @Test
    fun `import should continue after the app was closed`() = runTest {
        // Arrange
        source.onImport = { _, listener ->
            listener.importFolder(1, Result.IMPORTED, Result.IMPORTED)
            listener.onFolderStarted(folderId = 2, totalCount = 2)
            listener.onMessageProcessed(folderId = 2, Result.IMPORTED)
            awaitCancellation()
        }
        val oldTestSubject = createTestSubject()
        oldTestSubject.start(ACCOUNT_ID, IMPORT)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { oldTestSubject.run(ACCOUNT_ID) }
        job.cancelAndJoin()
        var remainingFolderIds = emptyList<Int>()
        source.onImport = { outlookImport, listener ->
            remainingFolderIds = outlookImport.folders.filterNot { it.isDone }.map { it.id }
            listener.importFolder(2, Result.IMPORTED, Result.IMPORTED)
        }

        // Act
        val testSubject = createTestSubject()
        val status = testSubject.getImport()?.status
        testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(status).isEqualTo(Status.WAITING)
        assertThat(remainingFolderIds).containsExactly(2)
        assertThat(testSubject.getImport()?.importedCount).isEqualTo(4)
        assertThat(testSubject.getImport()?.status).isEqualTo(Status.FINISHED)
    }

    @Test
    fun `pausing should stop the import until it is resumed`() = runTest {
        // Arrange
        source.onImport = { _, _ -> awaitCancellation() }
        val testSubject = createTestSubject()
        testSubject.start(ACCOUNT_ID, IMPORT)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { testSubject.run(ACCOUNT_ID) }

        // Act
        testSubject.pause(ACCOUNT_ID)
        job.cancelAndJoin()
        val pausedStatus = testSubject.getImport()?.status
        val pausedResult = testSubject.run(ACCOUNT_ID)
        testSubject.resume(ACCOUNT_ID)

        // Assert
        assertThat(pausedStatus).isEqualTo(Status.PAUSED)
        assertThat(pausedResult).isTrue()
        assertThat(testSubject.getImport()?.status).isEqualTo(Status.WAITING)
        assertThat(scheduler.events).containsExactly("schedule", "cancel", "schedule")
    }

    @Test
    fun `canceling should forget the import and release the file`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.start(ACCOUNT_ID, IMPORT)

        // Act
        testSubject.cancel(ACCOUNT_ID)

        // Assert
        assertThat(testSubject.getImport()).isNull()
        assertThat(createTestSubject().getImport()).isNull()
        assertThat(source.releasedFiles).containsExactly("content://file")
        assertThat(scheduler.events).containsExactly("schedule", "cancel")
    }

    @Test
    fun `run should stop if there is not enough space`() = runTest {
        // Arrange
        source.space = MIN_FREE_SPACE - 1
        source.onImport = { _, listener -> listener.onBeforeMessage() }
        val testSubject = createTestSubject()
        testSubject.start(ACCOUNT_ID, IMPORT)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isTrue()
        assertThat(testSubject.getImport()?.status).isEqualTo(Status.STORAGE_FULL)
    }

    @Test
    fun `run should stop if the file can't be read`() = runTest {
        // Arrange
        source.onImport = { _, _ -> throw OutlookImportException.FileUnavailable(null) }
        val testSubject = createTestSubject()
        testSubject.start(ACCOUNT_ID, IMPORT)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isTrue()
        assertThat(testSubject.getImport()?.status).isEqualTo(Status.FILE_UNAVAILABLE)
    }

    @Test
    fun `run should be repeated after an unexpected error`() = runTest {
        // Arrange
        source.onImport = { _, _ -> error("Unexpected") }
        val testSubject = createTestSubject()
        testSubject.start(ACCOUNT_ID, IMPORT)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isFalse()
        assertThat(testSubject.getImport()?.status).isEqualTo(Status.WAITING)
    }

    private fun OutlookImportListener.importFolder(id: Int, vararg results: Result) {
        onFolderStarted(id, results.size)
        results.forEach {
            onBeforeMessage()
            onMessageProcessed(id, it)
        }
        onFolderFinished(id)
    }

    private suspend fun DefaultOutlookImportManager.getImport() = observe(ACCOUNT_ID).first()

    private fun TestScope.createTestSubject() = DefaultOutlookImportManager(
        source = source,
        store = store,
        scheduler = scheduler,
        logger = TestLogger(),
        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val IMPORT = OutlookImport(
            fileUri = "content://file",
            fileId = "id",
            fileName = "archive",
            folders = listOf(
                OutlookImport.Folder(id = 1, path = listOf("Inbox"), totalCount = 3),
                OutlookImport.Folder(id = 2, path = listOf("Inbox", "Work"), totalCount = 2),
            ),
        )
    }
}
