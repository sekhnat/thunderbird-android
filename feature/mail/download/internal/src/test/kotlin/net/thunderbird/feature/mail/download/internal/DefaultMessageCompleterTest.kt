package net.thunderbird.feature.mail.download.internal

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.download.IncompleteMessage
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompleter.Result
import net.thunderbird.feature.mail.folder.FolderIdFactory

class DefaultMessageCompleterTest {
    private val source = FakeMessageCompletionSource()
    private val store = InMemoryMessageCompletionStore()
    private val timeSource = TestTimeSource()

    @Test
    fun `run should complete all messages in the given order`() = runTest {
        // Arrange
        addMessages("1", "2", "3")
        source.incompleteMessages += IncompleteMessage(FOLDER_2, "4")
        val testSubject = createTestSubject()

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(source.startedMessages).containsExactly("1", "2", "3", "4")
        assertThat(source.incompleteMessages).isEmpty()
        assertThat(store.attempts[ACCOUNT_ID]).isNull()
    }

    @Test
    fun `run should use small batches`() = runTest {
        // Arrange
        addMessages(*(1..BATCH_SIZE + 1).map { it.toString() }.toTypedArray())
        val testSubject = createTestSubject()

        // Act
        testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(source.batches.map { it.messageServerIds.size }).containsExactly(BATCH_SIZE, 1)
    }

    @Test
    fun `run should not start more messages in a batch that takes long`() = runTest {
        // Arrange
        addMessages("1", "2")
        source.onDownload = {
            timeSource += 21.seconds
            true
        }
        val testSubject = createTestSubject()

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(source.batches).hasSize(2)
        assertThat(source.startedMessages).containsExactly("1", "2")
    }

    @Test
    fun `run should end before the system stops it`() = runTest {
        // Arrange
        addMessages("1", "2", "3")
        source.onDownload = {
            timeSource += 5.minutes
            true
        }
        val testSubject = createTestSubject()

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.UNFINISHED)
        assertThat(source.startedMessages).containsExactly("1", "2")
    }

    @Test
    fun `run should give up on broken messages without holding up others`() = runTest {
        // Arrange
        addMessages("broken", "2")
        source.onDownload = { it.messageServerId != "broken" }

        // Act
        val result = createTestSubject().run(ACCOUNT_ID)
        val isNeeded = createTestSubject().isNeeded(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(isNeeded).isFalse()
        assertThat(source.startedMessages).containsExactly("broken", "2", "broken", "broken")
    }

    @Test
    fun `run should be repeated later if there is no connection, but not endlessly`() = runTest {
        // Arrange
        addMessages("huge")
        source.onDownload = { throw MailDownloadException.ConnectionFailed(null) }

        // Act
        val results = List(MAX_INTERRUPTIONS + 1) { createTestSubject().run(ACCOUNT_ID) }

        // Assert
        assertThat(results.count { it == Result.CONNECTION_FAILED }).isEqualTo(MAX_INTERRUPTIONS)
        assertThat(results.last()).isEqualTo(Result.DONE)
    }

    @Test
    fun `run should start with other messages after an interruption`() = runTest {
        // Arrange
        addMessages("1", "2")
        source.onDownload = { awaitCancellation() }
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { createTestSubject().run(ACCOUNT_ID) }
        job.cancelAndJoin()
        source.onDownload = { true }

        // Act
        val result = createTestSubject().run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(source.startedMessages).containsExactly("1", "2", "1")
    }

    @Test
    fun `run should skip a folder that can't be opened`() = runTest {
        // Arrange
        addMessages("1")
        source.incompleteMessages += IncompleteMessage(FOLDER_2, "2")
        source.onDownload = { if (it.folderId == FOLDER_1) throw MailDownloadException.FolderFailed(null) else true }
        val testSubject = createTestSubject()

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(source.startedMessages).containsExactly("1", "2")
    }

    @Test
    fun `run should stop if the login fails`() = runTest {
        // Arrange
        addMessages("1", "2")
        source.onDownload = { throw MailDownloadException.LoginFailed(null) }
        val testSubject = createTestSubject()

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(source.startedMessages).containsExactly("1")
    }

    @Test
    fun `run should stop when the storage is nearly full`() = runTest {
        // Arrange
        addMessages("1", "2")
        source.onDownload = {
            source.freeBytes = MIN_FREE_SPACE - 1
            true
        }
        val testSubject = createTestSubject()

        // Act
        val result = testSubject.run(ACCOUNT_ID)

        // Assert
        assertThat(result).isEqualTo(Result.DONE)
        assertThat(source.startedMessages).containsExactly("1")
    }

    @Test
    fun `isNeeded should be true if there are incomplete messages`() = runTest {
        // Arrange
        addMessages("1")

        // Act
        val result = createTestSubject().isNeeded(ACCOUNT_ID)

        // Assert
        assertThat(result).isTrue()
    }

    private fun addMessages(vararg messageServerIds: String) {
        source.incompleteMessages += messageServerIds.map { IncompleteMessage(FOLDER_1, it) }
    }

    private fun TestScope.createTestSubject() = DefaultMessageCompleter(
        source = source,
        store = store,
        logger = TestLogger(),
        timeSource = timeSource,
        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val FOLDER_1 = FolderIdFactory.create()
        val FOLDER_2 = FolderIdFactory.create()
    }
}
