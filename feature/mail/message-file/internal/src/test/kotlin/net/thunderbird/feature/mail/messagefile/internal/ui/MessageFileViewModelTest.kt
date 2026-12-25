package net.thunderbird.feature.mail.messagefile.internal.ui

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.messagefile.ChosenFolder
import net.thunderbird.feature.mail.messagefile.MessageFile
import net.thunderbird.feature.mail.messagefile.MessageFileError
import net.thunderbird.feature.mail.messagefile.MessageFileSource
import net.thunderbird.feature.mail.messagefile.internal.FakeMessageFileSource
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.CopyResult
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Dialog
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Effect
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Event
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.State

private const val URI = "content://file"
private val FILE = MessageFile("id", isEncrypted = false)
private val WORK = MessageFileSource.Account(AccountIdFactory.create(), "Work")
private val HOME = MessageFileSource.Account(AccountIdFactory.create(), "Home")
private val FOLDER = ChosenFolder(WORK.id, FolderIdFactory.create(), "Archive")

@OptIn(ExperimentalCoroutinesApi::class)
class MessageFileViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private var source = FakeMessageFileSource(accounts = listOf(WORK))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should open the file`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        assertThat(source.openedUris).containsExactly(URI)
        assertThat(testSubject.state.value).isEqualTo(State(file = FILE, hasAccounts = true))
        assertThat(testSubject.state.value.canCopy).isTrue()
    }

    @Test
    fun `should display an error if the file can't be opened`() = runTest(testDispatcher) {
        source.result = Outcome.Failure(MessageFileError.NOT_A_MESSAGE)

        val testSubject = createTestSubject()

        assertThat(testSubject.state.value).isEqualTo(State(error = MessageFileError.NOT_A_MESSAGE))
        assertThat(testSubject.state.value.canCopy).isFalse()
    }

    @Test
    fun `should not allow copying without an account`() = runTest(testDispatcher) {
        source = FakeMessageFileSource(accounts = emptyList())

        val testSubject = createTestSubject()

        assertThat(testSubject.state.value).isEqualTo(State(file = FILE))
        assertThat(testSubject.state.value.canCopy).isFalse()
    }

    @Test
    fun `should not ask for the account if there is only one`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.effect.test {
            testSubject.event(Event.OnCopyClick)

            assertThat(awaitItem()).isEqualTo(Effect.ChooseFolder(WORK.id))
        }
        assertThat(testSubject.state.value.dialog).isNull()
    }

    @Test
    fun `should ask for the account if there are several`() = runTest(testDispatcher) {
        source = FakeMessageFileSource(accounts = listOf(WORK, HOME))
        val testSubject = createTestSubject()

        testSubject.effect.test {
            testSubject.event(Event.OnCopyClick)
            assertThat(testSubject.state.value.dialog).isEqualTo(Dialog.ChooseAccount(persistentListOf(WORK, HOME)))

            testSubject.event(Event.OnAccountClick(HOME.id))

            assertThat(awaitItem()).isEqualTo(Effect.ChooseFolder(HOME.id))
        }
        assertThat(testSubject.state.value.dialog).isNull()
    }

    @Test
    fun `should copy without asking if nothing is uploaded`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnFolderChosen(FOLDER))

        assertThat(source.copies).containsExactly(Triple(FILE, FOLDER.accountId, FOLDER.folderId))
        assertThat(testSubject.state.value)
            .isEqualTo(State(file = FILE, hasAccounts = true, copyResult = CopyResult("Archive", isSuccessful = true)))
    }

    @Test
    fun `should ask before uploading`() = runTest(testDispatcher) {
        source.uploadFolders = setOf(FOLDER.folderId)
        val testSubject = createTestSubject()

        testSubject.event(Event.OnFolderChosen(FOLDER))

        assertThat(source.copies).isEmpty()
        assertThat(testSubject.state.value.dialog).isEqualTo(Dialog.ConfirmUpload(FOLDER))

        testSubject.event(Event.OnUploadConfirmed)

        assertThat(source.copies).containsExactly(Triple(FILE, FOLDER.accountId, FOLDER.folderId))
        assertThat(testSubject.state.value.dialog).isNull()
    }

    @Test
    fun `should not copy if the user doesn't want to upload the message`() = runTest(testDispatcher) {
        source.uploadFolders = setOf(FOLDER.folderId)
        val testSubject = createTestSubject()
        testSubject.event(Event.OnFolderChosen(FOLDER))

        testSubject.event(Event.OnDialogDismissed)
        testSubject.event(Event.OnUploadConfirmed)

        assertThat(source.copies).isEmpty()
        assertThat(testSubject.state.value).isEqualTo(State(file = FILE, hasAccounts = true))
    }

    @Test
    fun `should report if copying failed`() = runTest(testDispatcher) {
        source.isCopySuccessful = false
        val testSubject = createTestSubject()

        testSubject.event(Event.OnFolderChosen(FOLDER))
        assertThat(testSubject.state.value.copyResult).isEqualTo(CopyResult("Archive", isSuccessful = false))

        testSubject.event(Event.OnCopyResultShown)
        assertThat(testSubject.state.value).isEqualTo(State(file = FILE, hasAccounts = true))
    }

    @Test
    fun `should wait for the file if the screen was recreated while choosing a folder`() = runTest(testDispatcher) {
        val canOpen = CompletableDeferred<Unit>()
        source.beforeOpen = canOpen::await
        val testSubject = createTestSubject()

        testSubject.event(Event.OnFolderChosen(FOLDER))
        assertThat(source.copies).isEmpty()
        canOpen.complete(Unit)

        assertThat(source.copies).containsExactly(Triple(FILE, FOLDER.accountId, FOLDER.folderId))
    }

    @Test
    fun `should close the file at the end`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.onCleared()

        assertThat(source.closedFiles).containsExactly(FILE)
    }

    private fun createTestSubject() = MessageFileViewModel(URI, source)
}
