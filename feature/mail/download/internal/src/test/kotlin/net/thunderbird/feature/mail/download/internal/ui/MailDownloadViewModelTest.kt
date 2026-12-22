package net.thunderbird.feature.mail.download.internal.ui

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.download.DownloadableFolders
import net.thunderbird.feature.mail.download.FolderSize
import net.thunderbird.feature.mail.download.MailDownload.Status
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.internal.DefaultMailDownloadManager
import net.thunderbird.feature.mail.download.internal.FakeMailDownloadScheduler
import net.thunderbird.feature.mail.download.internal.FakeMailDownloadSource
import net.thunderbird.feature.mail.download.internal.InMemoryMailDownloadStore
import net.thunderbird.feature.mail.download.internal.MIN_FREE_SPACE
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Event
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.State
import net.thunderbird.feature.mail.folder.FolderIdFactory

@OptIn(ExperimentalCoroutinesApi::class)
class MailDownloadViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val source = FakeMailDownloadSource(
        folders = listOf(
            DownloadableFolders.Folder(INBOX, "Inbox", isIncludedByDefault = true),
            DownloadableFolders.Folder(SPAM, "Spam", isIncludedByDefault = false),
        ),
        sizes = mapOf(INBOX to FolderSize(10, 1000), SPAM to FolderSize(5, 200)),
    )
    private val manager = DefaultMailDownloadManager(
        source = source,
        store = InMemoryMailDownloadStore(),
        scheduler = FakeMailDownloadScheduler(),
        logger = TestLogger(),
        ioDispatcher = testDispatcher,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should display folders with their size and select the default ones`() = runTest(testDispatcher) {
        // Act
        val testSubject = createTestSubject()

        // Assert
        val state = testSubject.getSelection()
        assertThat(state.folders.map { it.isSelected }).containsExactly(true, false)
        assertThat(state.folders.map { it.messageCount }).containsExactly(10, 5)
        assertThat(state.messageCount).isEqualTo(10)
        assertThat(state.estimatedBytes).isEqualTo(1000)
        assertThat(state.isSpaceLow).isFalse()
    }

    @Test
    fun `should warn if there is not enough space`() = runTest(testDispatcher) {
        // Arrange
        source.freeBytes = MIN_FREE_SPACE + 999

        // Act
        val testSubject = createTestSubject()

        // Assert
        assertThat(testSubject.getSelection().isSpaceLow).isTrue()
    }

    @Test
    fun `should still allow to start if the size is not known`() = runTest(testDispatcher) {
        // Arrange
        source.onGetFolderSize = { throw MailDownloadException.ConnectionFailed(null) }

        // Act
        val testSubject = createTestSubject()

        // Assert
        assertThat(testSubject.getSelection().isIncomplete).isTrue()
        assertThat(testSubject.getSelection().canStart).isTrue()
    }

    @Test
    fun `should not start without a folder`() = runTest(testDispatcher) {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.OnFolderClick(INBOX))
        testSubject.event(Event.OnStartClick)

        // Assert
        assertThat(testSubject.getSelection().canStart).isFalse()
    }

    @Test
    fun `should start the download of the selected folders`() = runTest(testDispatcher) {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.OnFolderClick(SPAM))
        testSubject.event(Event.OnMeteredNetworkChange(isAllowed = true))
        testSubject.event(Event.OnStartClick)

        // Assert
        val download = manager.observe(ACCOUNT_ID).first()
        assertThat(testSubject.state.value).isEqualTo(State.Progress(checkNotNull(download)))
        assertThat(download.folders.map { it.id }).containsExactly(INBOX, SPAM)
        assertThat(download.totalCount).isEqualTo(15)
        assertThat(download.isMeteredNetworkAllowed).isTrue()
    }

    @Test
    fun `should pause, resume and cancel the download`() = runTest(testDispatcher) {
        // Arrange
        val testSubject = createTestSubject()
        testSubject.event(Event.OnStartClick)

        // Act & Assert
        testSubject.event(Event.OnPauseClick)
        assertThat(manager.observe(ACCOUNT_ID).first()?.status).isEqualTo(Status.PAUSED)

        testSubject.event(Event.OnResumeClick)
        assertThat(manager.observe(ACCOUNT_ID).first()?.status).isNotNull().isEqualTo(Status.WAITING)

        testSubject.event(Event.OnCancelClick)
        assertThat(testSubject.state.value).isInstanceOf<State.Selection>()
    }

    private fun MailDownloadViewModel.getSelection() = state.value as State.Selection

    private fun createTestSubject() = MailDownloadViewModel(
        accountId = ACCOUNT_ID,
        manager = manager,
        source = source,
        logger = TestLogger(),
    )

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val INBOX = FolderIdFactory.create()
        val SPAM = FolderIdFactory.create()
    }
}
