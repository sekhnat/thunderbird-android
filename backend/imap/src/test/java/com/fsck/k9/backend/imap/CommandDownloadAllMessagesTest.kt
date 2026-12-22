package com.fsck.k9.backend.imap

import app.k9mail.backend.testing.InMemoryBackendStorage
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.hasMessage
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.backend.api.BackendFolder.MoreMessages
import com.fsck.k9.backend.api.BackendStorage
import com.fsck.k9.backend.api.FolderInfo
import com.fsck.k9.backend.api.MessageDownloadListener
import com.fsck.k9.mail.FolderType
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.internet.MimeBodyPart
import com.fsck.k9.mail.internet.MimeMultipart
import com.fsck.k9.mail.testing.message.buildMessage
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.Flag
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val FOLDER_SERVER_ID = "FOLDER_ONE"

class CommandDownloadAllMessagesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val logger = TestLogger()
    private val backendStorage = InMemoryBackendStorage(logger).apply {
        createFolderUpdater().use { updater ->
            updater.createFolders(listOf(FolderInfo(FOLDER_SERVER_ID, FOLDER_SERVER_ID, FolderType.REGULAR)))
        }
    }
    private val backendFolder = backendStorage.getFolder(FOLDER_SERVER_ID)
    private val imapStore = TestImapStore()
    private val imapFolder = imapStore.addFolder(FOLDER_SERVER_ID)
    private val listener = RecordingListener()
    private val testSubject = CommandDownloadAllMessages(backendStorage, imapStore, logger)

    @Test
    fun `should download all messages completely`() = runTest {
        // Arrange
        addServerMessages(1L..45L)

        // Act
        testSubject.downloadAllMessages(FOLDER_SERVER_ID, listener)

        // Assert
        assertThat(backendFolder.getMessageServerIds()).isEqualTo((1..45).map { it.toString() }.toSet())
        assertThat(backendFolder.getMessageServerIds().all { it.isFullyDownloaded() }).isTrue()
        assertThat(backendFolder.getMoreMessages()).isEqualTo(MoreMessages.FALSE)
        assertThat(listener.events).containsExactly("started 45, 0", "batch", "20", "batch", "20", "batch", "5")
        assertThat(imapFolder.isClosed).isTrue()
    }

    @Test
    fun `should skip messages that are present and complete the others`() = runTest {
        // Arrange
        addServerMessages(1L..3L)
        addLocalMessage(uid = 1, MessageDownloadState.FULL)
        addLocalMessage(uid = 2, MessageDownloadState.PARTIAL)

        // Act
        testSubject.downloadAllMessages(FOLDER_SERVER_ID, listener)

        // Assert
        assertThat("2".isFullyDownloaded()).isTrue()
        assertThat(listener.events).containsExactly("started 3, 1", "batch", "2")
    }

    @Test
    fun `should not download messages again that were deleted on the device`() = runTest {
        // Arrange
        addServerMessages(1L..2L)
        val folderWithPlaceholder = object : BackendFolder by backendFolder {
            override fun isMessagePresent(messageServerId: String) =
                messageServerId == "2" || backendFolder.isMessagePresent(messageServerId)
        }
        val storage = object : BackendStorage by backendStorage {
            override fun getFolder(folderServerId: String) = folderWithPlaceholder
        }

        // Act
        CommandDownloadAllMessages(storage, imapStore, logger).downloadAllMessages(FOLDER_SERVER_ID, listener)

        // Assert
        assertThat(backendFolder.getMessageServerIds()).containsExactlyInAnyOrder("1")
    }

    @Test
    fun `should leave new messages to the regular sync`() = runTest {
        // Arrange
        addServerMessages(1L..3L)
        backendFolder.setFolderExtraNumber(EXTRA_HIGHEST_KNOWN_UID, 2)

        // Act
        testSubject.downloadAllMessages(FOLDER_SERVER_ID, listener)

        // Assert
        assertThat(backendFolder.getMessageServerIds()).containsExactlyInAnyOrder("1", "2")
    }

    @Test
    fun `should start with the newest messages and continue after being stopped`() = runTest {
        // Arrange
        addServerMessages(1L..30L)
        listener.onSecondBatch = { error("stopped") }

        // Act & Assert
        assertFailure { testSubject.downloadAllMessages(FOLDER_SERVER_ID, listener) }.hasMessage("stopped")
        assertThat(backendFolder.getMessageServerIds()).isEqualTo((11..30).map { it.toString() }.toSet())

        listener.onSecondBatch = {}
        testSubject.downloadAllMessages(FOLDER_SERVER_ID, listener)
        assertThat(backendFolder.getMessageServerIds().size).isEqualTo(30)
        assertThat(listener.events.takeLast(3)).containsExactly("started 30, 20", "batch", "10")
    }

    @Test
    fun `should skip messages that can't be saved`() = runTest {
        // Arrange
        addServerMessages(1L..3L)
        val brokenFolder = object : BackendFolder by backendFolder {
            override suspend fun saveMessage(message: Message, downloadState: MessageDownloadState) {
                check(message.uid != "2") { "broken" }
                backendFolder.saveMessage(message, downloadState)
            }
        }
        val storage = object : BackendStorage by backendStorage {
            override fun getFolder(folderServerId: String) = brokenFolder
        }

        // Act
        CommandDownloadAllMessages(storage, imapStore, logger).downloadAllMessages(FOLDER_SERVER_ID, listener)

        // Assert
        assertThat(backendFolder.getMessageServerIds()).containsExactlyInAnyOrder("1", "3")
        assertThat(listener.failureCount).isEqualTo(1)
    }

    @Test
    fun `should delete temporary files`() = runTest {
        // Arrange
        BinaryTempFileBody.setTempDirectory(temporaryFolder.root)
        val body = BinaryTempFileBody("7bit", logger).apply { outputStream.use { it.write(1) } }
        val part = MimeBodyPart.create(body, "application/octet-stream")
        val multipart = MimeMultipart.newInstance().apply { addBodyPart(part) }
        imapFolder.addMessage(uid = 1, createMessage().apply { this.body = multipart })
        val fileCountBefore = temporaryFolder.root.list()?.size

        // Act
        testSubject.downloadAllMessages(FOLDER_SERVER_ID, listener)

        // Assert
        assertThat(fileCountBefore).isEqualTo(1)
        assertThat(temporaryFolder.root.list()?.size).isEqualTo(0)
    }

    @Test
    fun `folder summary should contain number of messages`() = runTest {
        // Arrange
        addServerMessages(1L..3L)

        // Act
        val result = testSubject.getFolderSummary(FOLDER_SERVER_ID)

        // Assert
        assertThat(result.messageCount).isEqualTo(3)
    }

    @Test
    fun `samples should be spread evenly`() {
        assertThat((0..9).toList().takeEvenly(5)).containsExactly(0, 2, 4, 6, 8)
        assertThat((0..2).toList().takeEvenly(5)).containsExactly(0, 1, 2)
    }

    private fun String.isFullyDownloaded() = Flag.X_DOWNLOADED_FULL in backendFolder.getMessageFlags(this)

    private fun addServerMessages(uids: LongRange) = uids.forEach { imapFolder.addMessage(it, createMessage()) }

    private suspend fun addLocalMessage(uid: Long, downloadState: MessageDownloadState) {
        val message = createMessage().apply { setUid(uid.toString()) }
        backendFolder.saveMessage(message, downloadState)
    }

    private fun createMessage(): Message = buildMessage {
        header("Subject", "Test message")
        header("From", "alice@domain.example")
        header("Date", "Tue, 04 Jan 2022 10:00:00 +0100")
        textBody("Hello")
    }

    private class RecordingListener : MessageDownloadListener {
        val events = mutableListOf<String>()
        var failureCount = 0
        var onSecondBatch: () -> Unit = {}
        private var batchCount = 0
        private var processedCount = 0

        override fun onStarted(totalCount: Int, presentCount: Int) {
            batchCount = 0
            events += "started $totalCount, $presentCount"
        }

        override fun onBeforeBatch() {
            if (++batchCount == 2) onSecondBatch()
            processedCount = 0
            events += "batch"
        }

        override fun onMessageProcessed(isSuccessful: Boolean) {
            if (!isSuccessful) failureCount++
            if (processedCount > 0) events.removeAt(events.lastIndex)
            processedCount++
            events += processedCount.toString()
        }
    }
}
