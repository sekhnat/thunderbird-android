package com.fsck.k9.storage.messages

import app.k9mail.legacy.mailstore.SaveMessageData
import app.k9mail.legacy.message.extractors.PreviewResult
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeMessageHelper
import com.fsck.k9.mail.internet.TextBody
import com.fsck.k9.mailstore.StorageFilesProvider
import com.fsck.k9.message.extractors.BasicPartInfoExtractor
import com.fsck.k9.storage.RobolectricTest
import kotlinx.coroutines.flow.Flow
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.feature.account.AccountIdFactory
import org.junit.After
import org.junit.Test

/**
 * The search index has to stay up to date when messages are saved, copied, moved, and deleted.
 */
class SearchIndexUpdatesTest : RobolectricTest() {
    private val accountId = AccountIdFactory.create()
    private val uidPrefixProvider = FakeLocalMessageUidPrefixProvider()
    private val database = createDatabase()
    private val lockableDatabase = createLockableDatabaseMock(database)
    private val attachmentFileManager = AttachmentFileManager(
        UnusedStorageFilesProvider,
        UnusedGeneralSettingsManager,
        TestLogger(),
    )
    private val threadMessageOperations = ThreadMessageOperations()
    private val folder1 = database.createFolder()
    private val folder2 = database.createFolder()
    private val deleteMessageOperations = DeleteMessageOperations(lockableDatabase, attachmentFileManager)

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `saving a message should add it`() {
        saveMessage(subject = "Subject", text = "Text")

        assertThat(database.readSearchIndex()).containsExactly(entry(messageId = 1))
    }

    @Test
    fun `saving a message again should replace it, even if it is in the queue`() {
        // Arrange
        saveMessage(subject = "Old", text = "Old")
        database.execSQL("DELETE FROM messages_fulltext")
        database.addToSearchIndexQueue(messageId = 1, text = "Old")

        // Act
        saveMessage(subject = "Subject", text = "Text")

        // Assert
        assertThat(database.readSearchIndex()).containsExactly(entry(messageId = 1))
        assertQueueIsEmpty()
    }

    @Test
    fun `copying a message should add the copy`() {
        saveMessage(subject = "Subject", text = "Text")

        copyMessage()

        assertThat(database.readSearchIndex()).containsExactly(entry(messageId = 1), entry(messageId = 2))
    }

    @Test
    fun `copying a message from the queue should add the copy right away`() {
        // Arrange
        createQueuedMessage()

        // Act
        copyMessage()

        // Assert
        assertThat(database.readSearchIndex()).containsExactly(entry(messageId = 2))
        assertThat(database.readSearchIndexQueue()).containsExactly(1L)
    }

    @Test
    fun `moving a message should move the entry`() {
        saveMessage(subject = "Subject", text = "Text")

        moveMessage()

        assertThat(database.readSearchIndex()).containsExactly(entry(messageId = 2))
    }

    @Test
    fun `moving a message from the queue should add it right away`() {
        // Arrange
        createQueuedMessage()

        // Act
        moveMessage()

        // Assert
        assertThat(database.readSearchIndex()).containsExactly(entry(messageId = 2))
        assertQueueIsEmpty()
    }

    @Test
    fun `deleting a message should remove it`() {
        saveMessage(subject = "Subject", text = "Text")

        deleteMessageOperations.destroyMessages(folder1, listOf("uid"))

        assertThat(database.readSearchIndex()).isEmpty()
    }

    @Test
    fun `deleting a message from the queue should remove it`() {
        createQueuedMessage()

        deleteMessageOperations.destroyMessages(folder1, listOf("uid"))

        assertThat(database.readSearchIndex()).isEmpty()
        assertQueueIsEmpty()
    }

    private fun assertQueueIsEmpty() {
        assertThat(database.readSearchIndexQueue()).isEmpty()
        assertThat(database.readOldSearchIndex()).isEmpty()
    }

    private fun entry(messageId: Long) = SearchIndexEntry(
        messageId = messageId,
        subject = "Subject",
        senders = Address.pack(arrayOf(Address("sender@domain.example"))),
        recipients = Address.pack(arrayOf(Address("to@domain.example"))) + "  ",
        body = "Text",
    )

    private fun createQueuedMessage() {
        saveMessage(subject = "Subject", text = "Text")
        database.execSQL("DELETE FROM messages_fulltext")
        database.addToSearchIndexQueue(messageId = 1, text = "Text")
    }

    private fun saveMessage(subject: String, text: String) {
        val message = MimeMessage().apply {
            this.subject = subject
            setFrom(Address("sender@domain.example"))
            setHeader("To", "to@domain.example")
            MimeMessageHelper.setBody(this, TextBody(text))
        }
        SaveMessageOperations(
            lockableDatabase,
            attachmentFileManager,
            BasicPartInfoExtractor(),
            threadMessageOperations,
            accountId,
            uidPrefixProvider,
        ).saveRemoteMessage(folder1, messageServerId = "uid", message.toSaveMessageData(text))
    }

    private fun Message.toSaveMessageData(text: String) = SaveMessageData(
        message = this,
        subject = subject,
        date = 1,
        internalDate = 1,
        downloadState = MessageDownloadState.FULL,
        attachmentCount = 0,
        previewResult = PreviewResult.none(),
        textForSearchIndex = text,
        encryptionType = null,
    )

    private fun copyMessage() {
        CopyMessageOperations(
            lockableDatabase,
            attachmentFileManager,
            threadMessageOperations,
            accountId,
            uidPrefixProvider,
        ).copyMessage(messageId = 1, folder2)
    }

    private fun moveMessage() {
        MoveMessageOperations(lockableDatabase, threadMessageOperations, accountId, uidPrefixProvider, TestLogger())
            .moveMessage(messageId = 1, folder2)
    }

    // All message parts in this test are small enough to be stored in the database.
    private object UnusedStorageFilesProvider : StorageFilesProvider {
        override fun getDatabaseFile() = error("Not implemented")
        override fun getAttachmentDirectory() = error("Not implemented")
    }

    private object UnusedGeneralSettingsManager : GeneralSettingsManager {
        override fun save(config: GeneralSettings) = error("Not implemented")
        override fun getConfig(): GeneralSettings = error("Not implemented")
        override fun getConfigFlow(): Flow<GeneralSettings> = error("Not implemented")

        @Deprecated("Use getConfig() instead")
        override fun getSettings(): GeneralSettings = error("Not implemented")

        @Deprecated("Use getConfigFlow() instead")
        override fun getSettingsFlow(): Flow<GeneralSettings> = error("Not implemented")
    }
}
