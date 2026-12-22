package net.thunderbird.feature.mail.download.internal

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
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
import net.thunderbird.feature.mail.download.FolderDownloadListener
import net.thunderbird.feature.mail.download.MailDownload
import net.thunderbird.feature.mail.download.MailDownload.Status
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.folder.FolderIdFactory

class DefaultMailDownloadManagerTest {
    private val source = FakeMailDownloadSource()
    private val store = InMemoryMailDownloadStore()
    private val scheduler = FakeMailDownloadScheduler()

    @Test
    fun `start should schedule the download`() = runTest {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Assert
        assertThat(scheduler.events).containsExactly("schedule false")
        assertThat(testSubject.getDownload()?.status).isEqualTo(Status.WAITING)
    }

    @Test
    fun `run should download all folders`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { _, listener -> listener.download(total = 3, present = 1, failed = 1) }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isTrue()
        val download = testSubject.getDownload()
        assertThat(source.downloadedFolderIds).containsExactly(FOLDER_1, FOLDER_2)
        assertThat(download?.status).isEqualTo(Status.FINISHED)
        assertThat(download?.totalCount).isEqualTo(6)
        assertThat(download?.processedCount).isEqualTo(6)
        assertThat(download?.failedCount).isEqualTo(2)
    }

    @Test
    fun `run should be repeated if there is no connection and skip completed folders`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { id, _ -> if (id == FOLDER_2) throw MailDownloadException.ConnectionFailed(null) }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Act
        val result = testSubject.run(ACCOUNT_ID)
        val status = testSubject.getDownload()?.status
        source.onDownload = { _, _ -> }
        // The app was restarted in the meantime.
        val newTestSubject = createTestSubject()
        newTestSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isFalse()
        assertThat(status).isEqualTo(Status.WAITING)
        assertThat(source.downloadedFolderIds).containsExactly(FOLDER_1, FOLDER_2, FOLDER_2)
        assertThat(newTestSubject.getDownload()?.status).isEqualTo(Status.FINISHED)
    }

    @Test
    fun `run should skip folders that can't be downloaded`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { id, _ -> if (id == FOLDER_1) throw MailDownloadException.FolderFailed(null) }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Act
        testSubject.run(ACCOUNT_ID)

        // Assert
        val download = testSubject.getDownload()
        assertThat(download?.status).isEqualTo(Status.FINISHED)
        assertThat(download?.folders?.map { it.isSkipped }).isNotNull().containsExactly(true, false)
    }

    @Test
    fun `run should stop if there is not enough space`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.freeBytes = MIN_FREE_SPACE - 1
        source.onDownload = { _, listener -> listener.download(total = 3) }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isTrue()
        assertThat(testSubject.getDownload()?.status).isEqualTo(Status.STORAGE_FULL)
    }

    @Test
    fun `run should stop if login fails and continue after resume`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { _, _ -> throw MailDownloadException.LoginFailed(null) }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = true)

        // Act
        testSubject.run(ACCOUNT_ID)
        val status = testSubject.getDownload()?.status
        testSubject.resume(ACCOUNT_ID)

        // Assert
        assertThat(status).isEqualTo(Status.LOGIN_FAILED)
        assertThat(testSubject.getDownload()?.status).isEqualTo(Status.WAITING)
        assertThat(scheduler.events).containsExactly("schedule true", "schedule true")
    }

    @Test
    fun `pause should stop the download and keep its progress`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { _, listener ->
            listener.onStarted(totalCount = 5, presentCount = 2)
            awaitCancellation()
        }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { testSubject.run(ACCOUNT_ID) }

        // Act
        testSubject.pause(ACCOUNT_ID)
        job.cancelAndJoin()

        // Assert
        val download = createTestSubject().getDownload()
        assertThat(download?.status).isEqualTo(Status.PAUSED)
        assertThat(download?.processedCount).isEqualTo(2)
    }

    @Test
    fun `run should wait to continue if the system stops it`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { _, _ -> awaitCancellation() }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { testSubject.run(ACCOUNT_ID) }

        // Act
        job.cancelAndJoin()

        // Assert
        assertThat(testSubject.getDownload()?.status).isEqualTo(Status.WAITING)
    }

    @Test
    fun `run should be repeated after an unexpected error`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        source.onDownload = { _, _ -> error("unexpected") }
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isFalse()
        assertThat(testSubject.getDownload()?.status).isEqualTo(Status.WAITING)
    }

    @Test
    fun `cancel should forget the download`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.start(ACCOUNT_ID, FOLDERS, isMeteredNetworkAllowed = false)

        // Act
        testSubject.cancel(ACCOUNT_ID)
        testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(testSubject.getDownload()).isNull()
        assertThat(createTestSubject().getDownload()).isNull()
        assertThat(source.downloadedFolderIds).isEqualTo(emptyList())
    }

    private fun FolderDownloadListener.download(total: Int, present: Int = 0, failed: Int = 0) {
        onStarted(total, present)
        onBeforeBatch()
        repeat(total - present) { onMessageProcessed(isSuccessful = it >= failed) }
    }

    private suspend fun DefaultMailDownloadManager.getDownload() = observe(ACCOUNT_ID).first()

    private fun TestScope.createTestSubject() = DefaultMailDownloadManager(
        source = source,
        store = store,
        scheduler = scheduler,
        logger = TestLogger(),
        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val FOLDER_1 = FolderIdFactory.create()
        val FOLDER_2 = FolderIdFactory.create()
        val FOLDERS = listOf(MailDownload.Folder(FOLDER_1, "One"), MailDownload.Folder(FOLDER_2, "Two"))
    }
}
