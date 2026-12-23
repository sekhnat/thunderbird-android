package com.fsck.k9.storage.messages

import app.k9mail.legacy.mailstore.SearchIndexState
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.storage.RobolectricTest
import org.junit.After
import org.junit.Test

class SearchIndexOperationsTest : RobolectricTest() {
    private val database = createDatabase()
    private val folderId = database.createFolder()
    private val testSubject = SearchIndexOperations(createLockableDatabaseMock(database))

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `should index the newest messages first`() {
        // Arrange
        val oldMessage = createMessage("old", date = 1)
        val newMessage = createMessage("new", date = 3)
        createMessage("middle", date = 2)
        testSubject.queueAllMessages()

        // Act
        val result = testSubject.getQueuedMessages(limit = 1)

        // Assert
        assertThat(result).containsExactly(
            QueuedSearchIndexMessage(newMessage, folderId, "new", isMissing = false),
        )
        testSubject.indexQueuedMessages(mapOf(newMessage to null))
        assertThat(testSubject.getQueuedMessages(limit = 10)).extracting { it.messageServerId }
            .containsExactly("middle", "old")
        assertThat(database.readSearchIndex().map { it.messageId }).containsExactly(newMessage)
        assertThat(oldMessage).isEqualTo(1L)
    }

    @Test
    fun `should use the text of the old index for missing messages and remove it there`() {
        // Arrange
        val messageId = createMessage("uid", subject = "Subject")
        database.addToSearchIndexQueue(messageId, text = "Text")

        // Act
        testSubject.indexQueuedMessages(mapOf(messageId to null))

        // Assert
        assertThat(database.readSearchIndex()).containsExactly(
            SearchIndexEntry(messageId, subject = "Subject", senders = "", recipients = "  ", body = "Text"),
        )
        assertThat(database.readOldSearchIndex()).isEmpty()
        assertThat(database.readSearchIndexQueue()).isEmpty()
    }

    @Test
    fun `should replace the text when indexing again, or keep it if there is no new text`() {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        SearchIndexEntryOperations().createOrReplaceEntry(database, message1, "old 1")
        SearchIndexEntryOperations().createOrReplaceEntry(database, message2, "old 2")
        testSubject.queueAllMessages()

        // Act
        testSubject.indexQueuedMessages(mapOf(message1 to "new 1", message2 to null))

        // Assert
        assertThat(database.readSearchIndex().map { it.body }).containsExactly("new 1", "old 2")
    }

    @Test
    fun `should not overwrite a message that was saved in the meantime`() {
        // Arrange
        val messageId = createMessage("uid")
        testSubject.queueAllMessages()
        SearchIndexEntryOperations().createOrReplaceEntry(database, messageId, "current")

        // Act
        testSubject.indexQueuedMessages(mapOf(messageId to "outdated"))

        // Assert
        assertThat(database.readSearchIndex().map { it.body }).containsExactly("current")
    }

    @Test
    fun `should not add a message that was deleted in the meantime`() {
        // Arrange
        val messageId = createMessage("uid")
        testSubject.queueAllMessages()
        database.execSQL("DELETE FROM messages")

        // Act
        testSubject.indexQueuedMessages(mapOf(messageId to "text"))

        // Assert
        assertThat(database.readSearchIndex()).isEmpty()
        assertThat(testSubject.getState().queuedCount).isEqualTo(0)
    }

    @Test
    fun `should report the progress`() {
        // Arrange
        val message1 = createMessage("1")
        val message2 = createMessage("2")
        createMessage("3")
        database.addToSearchIndexQueue(message1)
        database.addToSearchIndexQueue(message2)

        // Act
        testSubject.queueAllMessages()
        testSubject.indexQueuedMessages(mapOf(message1 to null))

        // Assert
        assertThat(testSubject.getState()).isEqualTo(
            SearchIndexState(messageCount = 3, missingCount = 1, queuedCount = 2, queueTotal = 3),
        )
    }

    @Test
    fun `should keep missing messages in the queue when clearing it`() {
        // Arrange
        val message1 = createMessage("1")
        createMessage("2")
        database.addToSearchIndexQueue(message1)
        testSubject.queueAllMessages()

        // Act
        testSubject.clearQueue()

        // Assert
        assertThat(database.readSearchIndexQueue()).containsExactly(message1)
    }

    @Test
    fun `should ignore placeholders and generated attachment names`() {
        // Arrange
        database.createMessage(folderId, uid = "empty", empty = true)
        val rootPartId = database.createMessagePart(displayName = "noname.txt")
        database.createMessagePart(seq = 1, root = rootPartId.toInt(), displayName = "noname")
        database.createMessagePart(seq = 2, root = rootPartId.toInt(), displayName = "report.pdf")
        database.createMessagePart(seq = 3, root = rootPartId.toInt(), displayName = "photo.jpg")
        val messageId = database.createMessage(folderId, uid = "1", messagePartId = rootPartId)
        testSubject.queueAllMessages()

        // Act
        val messages = testSubject.getQueuedMessages(limit = 10)
        testSubject.indexQueuedMessages(messages.associate { it.messageId to null })

        // Assert
        assertThat(messages.map { it.messageId }).containsExactly(messageId)
        assertThat(database.readSearchIndex().map { it.attachments }).containsExactly("report.pdf photo.jpg")
    }

    private fun createMessage(uid: String, subject: String = "", date: Long = 0): Long {
        return database.createMessage(folderId, uid = uid, subject = subject, date = date)
    }
}
