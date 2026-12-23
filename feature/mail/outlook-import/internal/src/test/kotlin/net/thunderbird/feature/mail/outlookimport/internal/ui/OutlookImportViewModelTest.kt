package net.thunderbird.feature.mail.outlookimport.internal.ui

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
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
import net.thunderbird.feature.mail.outlookimport.ImportedFile
import net.thunderbird.feature.mail.outlookimport.OutlookFile
import net.thunderbird.feature.mail.outlookimport.OutlookImportException
import net.thunderbird.feature.mail.outlookimport.internal.DefaultOutlookImportManager
import net.thunderbird.feature.mail.outlookimport.internal.FakeOutlookImportScheduler
import net.thunderbird.feature.mail.outlookimport.internal.FakeOutlookImportSource
import net.thunderbird.feature.mail.outlookimport.internal.InMemoryOutlookImportStore
import net.thunderbird.feature.mail.outlookimport.internal.MIN_FREE_SPACE
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Effect
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Error
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Event
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.State

@OptIn(ExperimentalCoroutinesApi::class)
class OutlookImportViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val source = FakeOutlookImportSource()
    private val manager = DefaultOutlookImportManager(
        source = source,
        store = InMemoryOutlookImportStore(),
        scheduler = FakeOutlookImportScheduler(),
        logger = TestLogger(),
        ioDispatcher = testDispatcher,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should display files that were imported earlier`() = runTest(testDispatcher) {
        // Arrange
        source.importedFiles = listOf(IMPORTED_FILE)

        // Act
        val testSubject = createTestSubject()

        // Assert
        assertThat(testSubject.getStart().importedFiles).containsExactly(IMPORTED_FILE)
    }

    @Test
    fun `should let the user choose a file`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.effect.test {
            testSubject.event(Event.OnChooseFileClick)

            assertThat(awaitItem()).isEqualTo(Effect.ChooseFile)
        }
    }

    @Test
    fun `should display folders of the file and select the default ones`() = runTest(testDispatcher) {
        // Arrange
        source.onOpenFile = { FILE }
        source.space = MIN_FREE_SPACE + 500
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.OnFileChosen(FILE_URI))

        // Assert
        val state = testSubject.getSelection()
        assertThat(state.fileName).isEqualTo("archive")
        assertThat(state.folders.map { it.isSelected }).containsExactly(true, false)
        assertThat(state.messageCount).isEqualTo(10)
        assertThat(state.estimatedBytes).isEqualTo(1000)
        assertThat(state.damagedFolderCount).isEqualTo(1)
        assertThat(state.isSpaceLow).isTrue()
    }

    @Test
    fun `should start with the selected folders`() = runTest(testDispatcher) {
        // Arrange
        source.onOpenFile = { FILE }
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFileChosen(FILE_URI))

        // Act
        testSubject.event(Event.OnFolderClick(INBOX_ID))
        val canStartWithoutSelection = testSubject.getSelection().canStart
        testSubject.event(Event.OnFolderClick(DELETED_ID))
        testSubject.event(Event.OnStartClick)

        // Assert
        assertThat(canStartWithoutSelection).isFalse()
        val outlookImport = manager.observe(ACCOUNT_ID).first()
        assertThat(outlookImport).isNotNull()
        assertThat(outlookImport!!.folders.map { it.id }).containsExactly(DELETED_ID)
        assertThat(outlookImport.fileUri).isEqualTo(FILE_URI)
        assertThat(testSubject.state.value).isInstanceOf<State.Progress>()
    }

    @Test
    fun `should explain why a file can't be imported`() = runTest(testDispatcher) {
        val testCases = mapOf(
            OutlookImportException.InvalidFile(null) to Error.INVALID_FILE,
            OutlookImportException.UnsupportedFile(null) to Error.UNSUPPORTED_FILE,
            OutlookImportException.FileUnavailable(null) to Error.FILE_UNAVAILABLE,
            OutlookImportException.FileNotOnDevice(null) to Error.FILE_NOT_ON_DEVICE,
        )
        for ((exception, error) in testCases) {
            source.onOpenFile = { throw exception }
            val testSubject = createTestSubject()

            testSubject.event(Event.OnFileChosen(FILE_URI))

            assertThat(testSubject.getStart().error).isEqualTo(error)
        }
        assertThat(source.releasedFiles.size).isEqualTo(testCases.size)
    }

    @Test
    fun `should tell the user if there are no messages`() = runTest(testDispatcher) {
        // Arrange
        source.onOpenFile = { FILE.copy(folders = emptyList()) }
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.OnFileChosen(FILE_URI))

        // Assert
        assertThat(testSubject.getStart().error).isEqualTo(Error.NO_MESSAGES)
    }

    @Test
    fun `should only remove imported messages after confirmation`() = runTest(testDispatcher) {
        // Arrange
        source.importedFiles = listOf(IMPORTED_FILE)
        val testSubject = createTestSubject()

        // Act
        testSubject.event(Event.OnRemoveClick(IMPORTED_FILE))
        val fileToRemove = testSubject.getStart().fileToRemove
        testSubject.event(Event.OnRemoveDismissed)
        testSubject.event(Event.OnRemoveConfirmed)
        val remainingFiles = testSubject.getStart().importedFiles
        testSubject.event(Event.OnRemoveClick(IMPORTED_FILE))
        testSubject.event(Event.OnRemoveConfirmed)

        // Assert
        assertThat(fileToRemove).isEqualTo(IMPORTED_FILE)
        assertThat(remainingFiles).containsExactly(IMPORTED_FILE)
        assertThat(testSubject.getStart().importedFiles).isEmpty()
    }

    @Test
    fun `back should leave the folder selection first`() = runTest(testDispatcher) {
        // Arrange
        source.onOpenFile = { FILE }
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFileChosen(FILE_URI))

        testSubject.effect.test {
            // Act
            testSubject.event(Event.OnBackClick)

            // Assert
            assertThat(testSubject.state.value).isInstanceOf<State.Start>()
            assertThat(source.releasedFiles).containsExactly(FILE_URI)
            testSubject.event(Event.OnBackClick)
            assertThat(awaitItem()).isEqualTo(Effect.NavigateBack)
        }
    }

    @Test
    fun `should return to the start after canceling`() = runTest(testDispatcher) {
        // Arrange
        source.onOpenFile = { FILE }
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFileChosen(FILE_URI))
        testSubject.event(Event.OnStartClick)

        // Act
        testSubject.event(Event.OnCancelClick)

        // Assert
        assertThat(testSubject.state.value).isInstanceOf<State.Start>()
    }

    private fun OutlookImportViewModel.getStart() = state.value as State.Start

    private fun OutlookImportViewModel.getSelection() = state.value as State.Selection

    private fun createTestSubject() = OutlookImportViewModel(
        accountId = ACCOUNT_ID,
        manager = manager,
        source = source,
        logger = TestLogger(),
    )

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        const val FILE_URI = "content://file"
        const val INBOX_ID = 1
        const val DELETED_ID = 2
        val IMPORTED_FILE = ImportedFile(id = "id", name = "old", messageCount = 5)
        val FILE = OutlookFile(
            id = "id",
            name = "archive",
            folders = listOf(
                OutlookFile.Folder(INBOX_ID, listOf("Inbox"), 10, 1000, isIncludedByDefault = true),
                OutlookFile.Folder(DELETED_ID, listOf("Deleted"), 5, 200, isIncludedByDefault = false),
            ),
            damagedFolderCount = 1,
        )
    }
}
