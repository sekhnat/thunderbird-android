package com.fsck.k9.backend.imap

import app.k9mail.backend.testing.InMemoryBackendStorage
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.backend.api.BackendStorage
import com.fsck.k9.backend.api.FolderInfo
import com.fsck.k9.backend.api.MessageCompletionListener
import com.fsck.k9.mail.FolderType
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.testing.message.buildMessage
import java.io.IOException
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.core.common.mail.Flag
import org.junit.Test

private const val FOLDER_SERVER_ID = "FOLDER_ONE"

class CommandCompleteMessagesTest {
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
    private val testSubject = CommandCompleteMessages(backendStorage, imapStore, logger)

    @Test
    fun `should complete messages and keep the state of this device`() = runTest {
        // Arrange
        addPartialMessage(uid = 1)
        addPartialMessage(uid = 2)
        backendFolder.setMessageFlag("1", Flag.SEEN, true)
        backendFolder.setMessageFlag("1", Flag.FLAGGED, true)

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("2", "1"), listener)

        // Assert
        assertThat(backendFolder.getMessageFlags("1"))
            .containsExactlyInAnyOrder(Flag.SEEN, Flag.FLAGGED, Flag.X_DOWNLOADED_FULL)
        assertThat(backendFolder.getMessageFlags("2")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_FULL)
        assertThat(listener.startedMessages).containsExactly("2", "1")
        assertThat(listener.completedMessages).containsExactly("2", "1")
        assertThat(listener.failedMessages).isEmpty()
        assertThat(imapFolder.isClosed).isTrue()
    }

    @Test
    fun `should not bring back a message that was deleted during the download`() = runTest {
        // Arrange
        addPartialMessage(uid = 1)
        listener.onBefore = { backendFolder.destroyMessages(listOf("1")) }

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("1"), listener)

        // Assert
        assertThat(backendFolder.getMessageServerIds()).isEmpty()
    }

    @Test
    fun `should continue after a message that can't be saved`() = runTest {
        // Arrange
        addPartialMessage(uid = 1)
        addPartialMessage(uid = 2)
        val testSubject = createTestSubject { message -> check(message.uid != "1") { "broken" } }

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("1", "2"), listener)

        // Assert
        assertThat(listener.failedMessages).containsExactly("1")
        assertThat(backendFolder.getMessageFlags("2")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_FULL)
    }

    @Test
    fun `should report a lost connection`() = runTest {
        // Arrange
        addPartialMessage(uid = 1)
        val testSubject = createTestSubject { throw MessagingException("I/O error", IOException()) }

        // Act & Assert
        assertFailure { testSubject.completeMessages(FOLDER_SERVER_ID, listOf("1"), listener) }
            .isInstanceOf<MessagingException>()
        assertThat(listener.failedMessages).isEmpty()
        assertThat(imapFolder.isClosed).isTrue()
    }

    @Test
    fun `should stop when the listener wants to`() = runTest {
        // Arrange
        addPartialMessage(uid = 1)
        addPartialMessage(uid = 2)
        listener.maxCount = 1

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("1", "2"), listener)

        // Assert
        assertThat(backendFolder.getMessageFlags("1")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_FULL)
        assertThat(backendFolder.getMessageFlags("2")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_PARTIAL)
    }

    @Test
    fun `should not add content of other messages when the server assigned new IDs`() = runTest {
        // Arrange
        imapFolder.setUidValidity(1)
        backendFolder.updateUidValidity(imapFolder, logger)
        addPartialMessage(uid = 1)
        imapFolder.setUidValidity(2)

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("1"), listener)

        // Assert
        assertThat(backendFolder.getMessageServerIds()).isEmpty()
    }

    private fun createTestSubject(onComplete: (Message) -> Unit): CommandCompleteMessages {
        val folder = object : BackendFolder by backendFolder {
            override suspend fun completeMessage(message: Message) {
                onComplete(message)
                backendFolder.completeMessage(message)
            }
        }
        val storage = object : BackendStorage by backendStorage {
            override fun getFolder(folderServerId: String) = folder
        }
        return CommandCompleteMessages(storage, imapStore, logger)
    }

    private suspend fun addPartialMessage(uid: Long) {
        imapFolder.addMessage(uid, createMessage("Complete"))
        val message = createMessage("Partial").apply { setUid(uid.toString()) }
        backendFolder.saveMessage(message, MessageDownloadState.PARTIAL)
    }

    private fun createMessage(text: String): Message = buildMessage {
        header("Subject", "Test message")
        textBody(text)
    }

    private class RecordingListener : MessageCompletionListener {
        val startedMessages = mutableListOf<String>()
        val completedMessages = mutableListOf<String>()
        val failedMessages = mutableListOf<String>()
        var maxCount = Int.MAX_VALUE
        var onBefore: () -> Unit = {}

        override fun onBeforeMessage(messageServerId: String): Boolean {
            if (startedMessages.size == maxCount) return false
            startedMessages += messageServerId
            onBefore()
            return true
        }

        override fun onMessageCompleted(messageServerId: String) {
            completedMessages += messageServerId
        }

        override fun onMessageFailed(messageServerId: String) {
            failedMessages += messageServerId
        }
    }
}
