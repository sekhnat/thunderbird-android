package com.fsck.k9.storage.migrations

import android.database.sqlite.SQLiteDatabase
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.storage.messages.SearchIndexEntryOperations
import com.fsck.k9.storage.messages.createDatabase
import com.fsck.k9.storage.messages.createFolder
import com.fsck.k9.storage.messages.createMessage
import com.fsck.k9.storage.messages.createMessagePart
import com.fsck.k9.storage.messages.readOldSearchIndex
import com.fsck.k9.storage.messages.readSearchIndex
import com.fsck.k9.storage.messages.readSearchIndexQueue
import kotlin.test.Test
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTo93Test {
    private val database = createDatabaseVersion92()
    private val folderId = database.createFolder()

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `should queue all messages and keep their text`() {
        // Arrange
        val messageId = createMessage("uid1", text = "Text")
        val messageWithoutText = createMessage("uid2", text = null)
        database.createMessage(folderId, uid = "empty", empty = true)

        // Act
        MigrationTo93(database).replaceFulltextIndex()

        // Assert
        assertThat(database.readSearchIndex()).isEmpty()
        assertThat(database.readOldSearchIndex()).containsExactly(messageId)
        assertThat(database.readSearchIndexQueue()).containsExactly(messageId, messageWithoutText)
        assertThat(database.readQueueTotal()).isEqualTo(2)
    }

    @Test
    fun `messages should be movable to the new index`() {
        // Arrange
        val messageId = createMessage("uid1", text = "Text")
        MigrationTo93(database).replaceFulltextIndex()

        // Act
        SearchIndexEntryOperations().createOrReplaceEntry(database, messageId, text = null)

        // Assert
        assertThat(database.readSearchIndex().map { it.body }).containsExactly("Text")
        assertThat(database.readOldSearchIndex()).isEmpty()
        assertThat(database.readSearchIndexQueue()).isEmpty()
    }

    @Test
    fun `deleting a message should remove it from the search`() {
        // Arrange
        val message1 = createMessage("uid1", text = "Text 1")
        createMessage("uid2", text = "Text 2")
        MigrationTo93(database).replaceFulltextIndex()
        SearchIndexEntryOperations().createOrReplaceEntry(database, message1, text = null)

        // Act
        database.execSQL("DELETE FROM messages")

        // Assert
        assertThat(database.readSearchIndex()).isEmpty()
        assertThat(database.readOldSearchIndex()).isEmpty()
        assertThat(database.readSearchIndexQueue()).isEmpty()
    }

    private fun createMessage(uid: String, text: String?): Long {
        val messageId = database.createMessage(folderId, uid = uid, messagePartId = database.createMessagePart())
        if (text != null) {
            database.execSQL(
                "INSERT INTO messages_fulltext (docid, fulltext) VALUES (?, ?)",
                arrayOf<Any>(messageId, text),
            )
        }
        return messageId
    }

    private fun SQLiteDatabase.readQueueTotal(): Int {
        return rawQuery(
            "SELECT value_integer FROM account_extra_values WHERE name = 'searchIndexQueueTotal'",
            null,
        ).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
    }

    /**
     * Reverts the changes of the migration, because the other tables are still the same.
     */
    private fun createDatabaseVersion92(): SQLiteDatabase {
        return createDatabase().apply {
            execSQL("DROP TRIGGER delete_message")
            execSQL("DROP TABLE fulltext_queue")
            execSQL("DROP TABLE messages_fulltext_old")
            execSQL("DROP TABLE messages_fulltext")
            execSQL("CREATE VIRTUAL TABLE messages_fulltext USING fts4 (fulltext)")
            execSQL(
                "CREATE TRIGGER delete_message " +
                    "BEFORE DELETE ON messages " +
                    "BEGIN " +
                    "DELETE FROM message_parts WHERE root = OLD.message_part_id; " +
                    "DELETE FROM messages_fulltext WHERE docid = OLD.id; " +
                    "DELETE FROM threads WHERE message_id = OLD.id; " +
                    "END",
            )
        }
    }
}
