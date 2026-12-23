package com.fsck.k9.backend.pop3

import app.k9mail.backend.testing.InMemoryBackendStorage
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEmpty
import assertk.assertions.isInstanceOf
import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.backend.api.BackendStorage
import com.fsck.k9.backend.api.FolderInfo
import com.fsck.k9.backend.api.MessageCompletionListener
import com.fsck.k9.mail.AuthType
import com.fsck.k9.mail.ConnectionSecurity
import com.fsck.k9.mail.FolderType
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.ServerSettings
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.ssl.TrustedSocketFactory
import com.fsck.k9.mail.store.pop3.Pop3Store
import com.fsck.k9.mail.testing.message.buildMessage
import java.io.ByteArrayOutputStream
import java.net.Socket
import java.net.SocketAddress
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.core.common.mail.Flag
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val FOLDER_SERVER_ID = "INBOX"

class CommandCompleteMessagesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val logger = TestLogger()
    private val socketFactory = FakeSocketFactory()
    private val backendStorage = InMemoryBackendStorage(logger).apply {
        createFolderUpdater().use { updater ->
            updater.createFolders(listOf(FolderInfo(FOLDER_SERVER_ID, "Inbox", FolderType.INBOX)))
        }
    }
    private val backendFolder = backendStorage.getFolder(FOLDER_SERVER_ID)
    private val pop3Store = Pop3Store(
        ServerSettings(
            type = "pop3",
            host = "127.0.0.1",
            port = 995,
            connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
            authenticationType = AuthType.PLAIN,
            username = "user",
            password = "password",
            clientCertificateAlias = null,
        ),
        socketFactory,
        logger,
    )
    private val listener = RecordingListener()
    private val testSubject = CommandCompleteMessages(backendStorage, pop3Store, logger)

    @Before
    fun setUp() {
        BinaryTempFileBody.setTempDirectory(temporaryFolder.root)
    }

    @Test
    fun `should complete messages and keep the state of this device`() = runTest {
        // Arrange
        addPartialMessage("one")
        addPartialMessage("two")
        backendFolder.setMessageFlag("one", Flag.SEEN, true)
        backendFolder.setMessageFlag("one", Flag.FLAGGED, true)
        socketFactory.responses = UIDL_RESPONSE + MESSAGE_RESPONSE + MESSAGE_RESPONSE + QUIT_RESPONSE

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("two", "one"), listener)

        // Assert
        assertThat(backendFolder.getMessageFlags("one"))
            .containsExactlyInAnyOrder(Flag.SEEN, Flag.FLAGGED, Flag.X_DOWNLOADED_FULL)
        assertThat(backendFolder.getMessageFlags("two")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_FULL)
        assertThat(listener.completedMessages).containsExactly("two", "one")
        assertThat(socketFactory.commands.takeLast(4)).containsExactly("UIDL", "RETR 2", "RETR 1", "QUIT")
    }

    @Test
    fun `downloading a complete message manually should keep the state of this device`() = runTest {
        // Arrange
        addPartialMessage("one")
        backendFolder.setMessageFlag("one", Flag.SEEN, true)
        backendFolder.setMessageFlag("one", Flag.FLAGGED, true)
        socketFactory.responses = UIDL_RESPONSE + MESSAGE_RESPONSE + QUIT_RESPONSE

        // Act
        CommandDownloadMessage(backendStorage, pop3Store).downloadCompleteMessage(FOLDER_SERVER_ID, "one")

        // Assert
        assertThat(backendFolder.getMessageFlags("one"))
            .containsExactlyInAnyOrder(Flag.SEEN, Flag.FLAGGED, Flag.X_DOWNLOADED_FULL)
    }

    @Test
    fun `should continue after a message the server doesn't return`() = runTest {
        // Arrange
        addPartialMessage("one")
        addPartialMessage("two")
        socketFactory.responses = UIDL_RESPONSE + "-ERR no such message\r\n" + MESSAGE_RESPONSE + QUIT_RESPONSE

        // Act
        testSubject.completeMessages(FOLDER_SERVER_ID, listOf("one", "two"), listener)

        // Assert
        assertThat(listener.failedMessages).containsExactly("one")
        assertThat(backendFolder.getMessageFlags("one")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_PARTIAL)
        assertThat(backendFolder.getMessageFlags("two")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_FULL)
    }

    @Test
    fun `should not use the connection any longer after a message that can't be processed`() = runTest {
        // Arrange
        addPartialMessage("one")
        addPartialMessage("two")
        socketFactory.responses = UIDL_RESPONSE + MESSAGE_RESPONSE + QUIT_RESPONSE
        val brokenFolder = object : BackendFolder by backendFolder {
            override suspend fun completeMessage(message: Message) = error("broken")
        }
        val storage = object : BackendStorage by backendStorage {
            override fun getFolder(folderServerId: String) = brokenFolder
        }

        // Act
        CommandCompleteMessages(storage, pop3Store, logger)
            .completeMessages(FOLDER_SERVER_ID, listOf("one", "two"), listener)

        // Assert
        assertThat(listener.startedMessages).containsExactly("one")
        assertThat(listener.failedMessages).containsExactly("one")
    }

    @Test
    fun `should report a lost connection`() = runTest {
        // Arrange
        addPartialMessage("one")
        socketFactory.responses = UIDL_RESPONSE

        // Act & Assert
        assertFailure { testSubject.completeMessages(FOLDER_SERVER_ID, listOf("one"), listener) }
            .isInstanceOf<MessagingException>()
        assertThat(listener.failedMessages).isEmpty()
        assertThat(backendFolder.getMessageFlags("one")).containsExactlyInAnyOrder(Flag.X_DOWNLOADED_PARTIAL)
    }

    private suspend fun addPartialMessage(uid: String) {
        val message = buildMessage { textBody("Partial") }.apply { setUid(uid) }
        backendFolder.saveMessage(message, MessageDownloadState.PARTIAL)
    }

    private class RecordingListener : MessageCompletionListener {
        val startedMessages = mutableListOf<String>()
        val completedMessages = mutableListOf<String>()
        val failedMessages = mutableListOf<String>()

        override fun onBeforeMessage(messageServerId: String): Boolean {
            startedMessages += messageServerId
            return true
        }

        override fun onMessageCompleted(messageServerId: String) {
            completedMessages += messageServerId
        }

        override fun onMessageFailed(messageServerId: String) {
            failedMessages += messageServerId
        }
    }

    private class FakeSocketFactory : TrustedSocketFactory {
        var responses = ""
        private val output = ByteArrayOutputStream()
        val commands: List<String> get() = output.toString().trim().lines().map { it.trim() }

        override fun createSocket(socket: Socket?, host: String, port: Int, clientCertificateAlias: String?): Socket {
            return FakeSocket(LOGIN_RESPONSE + responses, output)
        }
    }

    private class FakeSocket(responses: String, private val output: ByteArrayOutputStream) : Socket() {
        private val input = responses.byteInputStream()

        override fun connect(endpoint: SocketAddress, timeout: Int) = Unit
        override fun setSoTimeout(timeout: Int) = Unit
        override fun isConnected() = true
        override fun isClosed() = false
        override fun getInputStream() = input
        override fun getOutputStream() = output
    }

    private companion object {
        const val LOGIN_RESPONSE = "+OK ready\r\n-ERR CAPA unsupported\r\n+OK user accepted\r\n+OK authenticated\r\n" +
            "+OK 2 2000\r\n"
        const val UIDL_RESPONSE = "+OK\r\n1 one\r\n2 two\r\n.\r\n"
        const val MESSAGE_RESPONSE = "+OK\r\nSubject: Test\r\nContent-Type: text/plain\r\n\r\nComplete\r\n.\r\n"
        const val QUIT_RESPONSE = "+OK bye\r\n"
    }
}
