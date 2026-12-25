package net.thunderbird.feature.mail.outlookexport.internal.ui

import app.cash.turbine.test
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
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportableFolder
import net.thunderbird.feature.mail.outlookexport.internal.DefaultOutlookExportManager
import net.thunderbird.feature.mail.outlookexport.internal.FakeOutlookExportScheduler
import net.thunderbird.feature.mail.outlookexport.internal.FakeOutlookExportSource
import net.thunderbird.feature.mail.outlookexport.internal.InMemoryOutlookExportStore
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Effect
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Event
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.State

private const val URI = "content://file"
private const val GIGABYTE = 1024L * 1024 * 1024
private val INBOX = createFolder("Inbox", messageCount = 10, incompleteCount = 2, estimatedGigabytes = 40)
private val SENT = createFolder("Sent", messageCount = 5, incompleteCount = 0, estimatedGigabytes = 1)
private val SPAM = createFolder("Spam", messageCount = 3, incompleteCount = 1, estimatedGigabytes = 10)
    .copy(isIncludedByDefault = false)

private fun createFolder(name: String, messageCount: Int, incompleteCount: Int, estimatedGigabytes: Int) =
    ExportableFolder(
        id = FolderIdFactory.create(),
        name = name,
        messageCount = messageCount,
        incompleteCount = incompleteCount,
        estimatedBytes = estimatedGigabytes * GIGABYTE,
        isIncludedByDefault = true,
    )

@OptIn(ExperimentalCoroutinesApi::class)
class OutlookExportViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val accountId = AccountIdFactory.create()
    private val source = FakeOutlookExportSource().apply { folders = listOf(INBOX, SENT, SPAM) }
    private val manager = DefaultOutlookExportManager(
        source = source,
        store = InMemoryOutlookExportStore(),
        scheduler = FakeOutlookExportScheduler(),
        logger = TestLogger(),
        ioDispatcher = testDispatcher,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should select the default folders`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        val selection = testSubject.getSelection()
        assertThat(selection.folders.filter { it.isSelected }.map { it.folder }).containsExactly(INBOX, SENT)
        assertThat(selection.messageCount).isEqualTo(15)
        assertThat(selection.incompleteCount).isEqualTo(2)
        assertThat(selection.estimatedBytes).isEqualTo(41 * GIGABYTE)
        assertThat(selection.isTooLargeForOutlook).isFalse()
        assertThat(selection.isCompletingMessages).isTrue()
    }

    @Test
    fun `should warn about files that are too large for Outlook`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnFolderClick(SPAM.id))

        assertThat(testSubject.getSelection().isTooLargeForOutlook).isTrue()
    }

    @Test
    fun `should not start without a folder`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFolderClick(INBOX.id))
        testSubject.event(Event.OnFolderClick(SENT.id))

        testSubject.effect.test {
            testSubject.event(Event.OnStartClick)
            expectNoEvents()
        }

        assertThat(testSubject.getSelection().canStart).isFalse()
    }

    @Test
    fun `should start the export with the chosen file`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFolderClick(SENT.id))

        testSubject.effect.test {
            testSubject.event(Event.OnStartClick)
            assertThat(awaitItem()).isEqualTo(Effect.ChooseFile("Work.pst"))
        }
        testSubject.event(Event.OnFileChosen(URI))

        val export = manager.observe(accountId).first()
        assertThat(export).isNotNull()
        assertThat(export!!.fileUri).isEqualTo(URI)
        assertThat(export.folderIds).containsExactly(INBOX.id)
        assertThat(export.isCompletingMessages).isTrue()
        assertThat(testSubject.state.value).isEqualTo(State.Progress(export))
    }

    @Test
    fun `should not download anything if the user doesn't want it, or nothing is missing`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()
        testSubject.event(Event.OnCompleteMessagesChange(false))
        testSubject.event(Event.OnFileChosen(URI))
        assertThat(manager.observe(accountId).first()!!.isCompletingMessages).isFalse()
        testSubject.event(Event.OnCancelClick)

        testSubject.event(Event.OnCompleteMessagesChange(true))
        testSubject.event(Event.OnFolderClick(INBOX.id))
        testSubject.event(Event.OnFileChosen(URI))
        assertThat(manager.observe(accountId).first()!!.isCompletingMessages).isFalse()
    }

    @Test
    fun `should keep the selection when loading the folders again`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFolderClick(INBOX.id))
        testSubject.event(Event.OnFolderClick(SPAM.id))
        testSubject.event(Event.OnCompleteMessagesChange(false))
        source.folders = listOf(INBOX.copy(messageCount = 20), SENT, SPAM.copy(messageCount = 4))

        testSubject.event(Event.OnResume)

        val selection = testSubject.getSelection()
        assertThat(selection.folders.map { it.isSelected }).containsExactly(false, true, true)
        assertThat(selection.messageCount).isEqualTo(9)
        assertThat(selection.isCompletingMessages).isFalse()
    }

    @Test
    fun `should delete the file if the selection is no longer known`() = runTest(testDispatcher) {
        source.folders = emptyList()
        val testSubject = createTestSubject()

        testSubject.event(Event.OnFileChosen(URI))

        assertThat(source.calls).containsExactly("deleteFile $URI")
    }

    @Test
    fun `should display the selection again after canceling`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFileChosen(URI))

        testSubject.event(Event.OnCancelClick)

        assertThat(testSubject.state.value).isInstanceOf<State.Selection>()
    }

    private fun createTestSubject() = OutlookExportViewModel(accountId, manager, source)

    private fun OutlookExportViewModel.getSelection() = state.value as State.Selection
}
