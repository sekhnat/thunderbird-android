package net.thunderbird.feature.mail.outlookexport.internal

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFailure
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExport.Status
import net.thunderbird.feature.mail.outlookexport.OutlookExportException
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.Result

private const val URI = "content://file"

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultOutlookExportManagerTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val accountId = AccountIdFactory.create()
    private val source = FakeOutlookExportSource()
    private val store = InMemoryOutlookExportStore()
    private val scheduler = FakeOutlookExportScheduler()
    private val testSubject = createTestSubject()
    private val export = OutlookExport(URI, listOf(FolderIdFactory.create()), isCompletingMessages = false)

    @Test
    fun `start should schedule the export`() = runTest(testDispatcher) {
        testSubject.start(accountId, export)

        assertThat(testSubject.observe(accountId).first()).isEqualTo(export)
        assertThat(scheduler.calls).containsExactly("schedule")
        assertThat(source.calls).containsExactly("keepAccess $URI")
    }

    @Test
    fun `run should export messages and count the results`() = runTest(testDispatcher) {
        source.results = listOf(Result.EXPORTED, Result.INCOMPLETE, Result.FAILED, Result.EXPORTED)
        testSubject.start(accountId, export)

        val isDone = testSubject.run(accountId)

        assertThat(isDone).isTrue()
        val result = testSubject.observe(accountId).first()!!
        assertThat(result.status).isEqualTo(Status.FINISHED)
        assertThat(result.totalCount).isEqualTo(4)
        assertThat(result.processedCount).isEqualTo(4)
        assertThat(result.exportedCount).isEqualTo(3)
        assertThat(result.incompleteCount).isEqualTo(1)
        assertThat(result.failedCount).isEqualTo(1)
        assertThat(result.currentFolder).isNull()
        assertThat(source.calls).containsExactly("keepAccess $URI", "exportMessages", "releaseFile $URI")
    }

    @Test
    fun `missing parts should be downloaded first`() = runTest(testDispatcher) {
        source.results = listOf(Result.EXPORTED)
        source.onComplete = { listener ->
            listener.onStarted(3)
            listener.onMessageProcessed()
            val current = testSubject.observe(accountId).first()!!
            assertThat(current.status).isEqualTo(Status.DOWNLOADING)
            assertThat(current.processedCount).isEqualTo(1)
            throw IOException("Connection lost")
        }
        testSubject.start(accountId, export.copy(isCompletingMessages = true))

        testSubject.run(accountId)

        assertThat(source.calls.drop(1)).containsExactly("completeMessages", "exportMessages", "releaseFile $URI")
        val result = testSubject.observe(accountId).first()!!
        assertThat(result.status).isEqualTo(Status.FINISHED)
        assertThat(result.totalCount).isEqualTo(1)
        assertThat(result.processedCount).isEqualTo(1)
    }

    @Test
    fun `problems with the file should stop the export and delete the file`() = runTest(testDispatcher) {
        val problems = mapOf(
            OutlookExportException.StorageFull(null) to Status.STORAGE_FULL,
            OutlookExportException.FileUnavailable(null) to Status.FILE_UNAVAILABLE,
        )

        problems.forEach { (exception, status) ->
            source.calls.clear()
            source.onExport = { throw exception }
            testSubject.start(accountId, export)

            assertThat(testSubject.run(accountId)).isTrue()

            assertThat(testSubject.observe(accountId).first()?.status).isEqualTo(status)
            assertThat(source.calls.last()).isEqualTo("deleteFile $URI")
        }
    }

    @Test
    fun `canceling should delete the incomplete file`() = runTest(testDispatcher) {
        testSubject.start(accountId, export)

        testSubject.cancel(accountId)

        assertThat(testSubject.observe(accountId).first()).isNull()
        assertThat(store.load(accountId)).isNull()
        assertThat(scheduler.calls).containsExactly("schedule", "cancel")
        assertThat(source.calls.last()).isEqualTo("deleteFile $URI")
    }

    @Test
    fun `finished file should be kept`() = runTest(testDispatcher) {
        testSubject.start(accountId, export)
        testSubject.run(accountId)

        testSubject.cancel(accountId)

        assertThat(testSubject.observe(accountId).first()).isNull()
        assertThat(source.calls.last()).isEqualTo("releaseFile $URI")
    }

    @Test
    fun `export should start again after the system stopped it`() = runTest(testDispatcher) {
        // Arrange
        source.results = listOf(Result.EXPORTED, Result.EXPORTED)
        source.onExport = { throw CancellationException() }
        testSubject.start(accountId, export)

        // Act
        val result = runCatching { testSubject.run(accountId) }

        // Assert
        assertThat(result).isFailure().isInstanceOf<CancellationException>()
        assertThat(testSubject.observe(accountId).first()?.status).isEqualTo(Status.WAITING)

        // Act
        source.onExport = {}
        val restartedTestSubject = createTestSubject()
        restartedTestSubject.run(accountId)

        // Assert
        val export = restartedTestSubject.observe(accountId).first()!!
        assertThat(export.status).isEqualTo(Status.FINISHED)
        assertThat(export.processedCount).isEqualTo(2)
    }

    @Test
    fun `export should not be started again forever`() = runTest(testDispatcher) {
        source.onExport = { throw IllegalStateException() }
        testSubject.start(accountId, export)

        repeat(MAX_ATTEMPTS) { assertThat(testSubject.run(accountId)).isFalse() }
        assertThat(testSubject.run(accountId)).isTrue()

        assertThat(testSubject.observe(accountId).first()?.status).isEqualTo(Status.INTERRUPTED)
        assertThat(source.calls.count { it == "exportMessages" }).isEqualTo(MAX_ATTEMPTS)
        assertThat(source.calls.last()).isEqualTo("deleteFile $URI")
    }

    @Test
    fun `run without an export should do nothing`() = runTest(testDispatcher) {
        assertThat(testSubject.run(accountId)).isTrue()

        testSubject.start(accountId, export)
        testSubject.run(accountId)
        source.calls.clear()
        assertThat(testSubject.run(accountId)).isTrue()
        assertThat(source.calls).isEqualTo(emptyList<String>())
    }

    private fun createTestSubject(): DefaultOutlookExportManager {
        return DefaultOutlookExportManager(source, store, scheduler, TestLogger(), testDispatcher)
    }
}
