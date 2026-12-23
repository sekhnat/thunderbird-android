package com.fsck.k9.storage.migrations

import android.database.sqlite.SQLiteDatabase

/**
 * Creates a search index that also contains the subject, the addresses, and the names of the attachments.
 *
 * Adding all messages to it can take minutes, so that is done in the background. Until then, the messages are listed in
 * `fulltext_queue`, and the text of the messages stays in the old index.
 */
internal class MigrationTo93(private val db: SQLiteDatabase) {
    fun replaceFulltextIndex() {
        // Recent versions of SQLite would change the trigger to use the renamed table
        db.execSQL("DROP TRIGGER IF EXISTS delete_message")

        db.execSQL("ALTER TABLE messages_fulltext RENAME TO messages_fulltext_old")
        db.execSQL(
            "CREATE VIRTUAL TABLE messages_fulltext " +
                "USING fts4 (subject, senders, recipients, body, attachments, tokenize=unicode61)",
        )

        createQueue()
        createDeleteMessageTrigger()
    }

    private fun createQueue() {
        db.execSQL(
            "CREATE TABLE fulltext_queue (" +
                "message_id INTEGER PRIMARY KEY, " +
                "date INTEGER, " +
                "is_missing INTEGER NOT NULL" +
                ")",
        )
        // Messages without parts are placeholders
        db.execSQL(
            "INSERT INTO fulltext_queue (message_id, date, is_missing) " +
                "SELECT id, date, 1 FROM messages WHERE empty = 0 AND message_part_id IS NOT NULL",
        )
        db.execSQL("CREATE INDEX fulltext_queue_date ON fulltext_queue(date)")
        db.execSQL(
            "INSERT OR REPLACE INTO account_extra_values (name, value_integer) " +
                "SELECT 'searchIndexQueueTotal', COUNT(*) FROM fulltext_queue",
        )
    }

    private fun createDeleteMessageTrigger() {
        db.execSQL(
            "CREATE TRIGGER delete_message " +
                "BEFORE DELETE ON messages " +
                "BEGIN " +
                "DELETE FROM message_parts WHERE root = OLD.message_part_id; " +
                "DELETE FROM messages_fulltext WHERE docid = OLD.id; " +
                "DELETE FROM messages_fulltext_old WHERE docid = OLD.id; " +
                "DELETE FROM fulltext_queue WHERE message_id = OLD.id; " +
                "DELETE FROM threads WHERE message_id = OLD.id; " +
                "END",
        )
    }
}
