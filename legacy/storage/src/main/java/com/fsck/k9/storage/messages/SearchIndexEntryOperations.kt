package com.fsck.k9.storage.messages

import android.database.sqlite.SQLiteDatabase
import androidx.core.database.getStringOrNull

/**
 * Keeps the entry of a message in the search index up to date.
 *
 * Messages in `fulltext_queue` are added to the index later, see [SearchIndexOperations]. This is done right away if
 * the message changes.
 */
internal class SearchIndexEntryOperations {
    /**
     * @param text The text of the message. If it is `null`, the text that was added before is kept.
     */
    fun createOrReplaceEntry(database: SQLiteDatabase, messageId: Long, text: String?) {
        val arguments = arrayOf<Any?>(text ?: getText(database, messageId), messageId)
        database.execSQL(
            """
INSERT OR REPLACE INTO messages_fulltext (docid, subject, senders, recipients, body, attachments)
SELECT
  id,
  subject,
  sender_list,
  COALESCE(to_list, '') || ' ' || COALESCE(cc_list, '') || ' ' || COALESCE(bcc_list, ''),
  ?,
  (
    SELECT GROUP_CONCAT(display_name, ' ')
    FROM message_parts
    WHERE root = messages.message_part_id AND display_name <> 'noname' AND display_name NOT LIKE 'noname.%'
  )
FROM messages
WHERE id = ?
            """,
            arguments,
        )
        removeFromQueue(database, messageId)
    }

    fun copyEntry(database: SQLiteDatabase, sourceMessageId: Long, destinationMessageId: Long) {
        createOrReplaceEntry(database, destinationMessageId, getText(database, sourceMessageId))
    }

    /**
     * The content must have been moved already. So the new entry is created from the destination message.
     */
    fun moveEntry(database: SQLiteDatabase, sourceMessageId: Long, destinationMessageId: Long) {
        copyEntry(database, sourceMessageId, destinationMessageId)
        deleteEntry(database, sourceMessageId)
    }

    fun deleteEntry(database: SQLiteDatabase, messageId: Long) {
        database.delete("messages_fulltext", "docid = ?", arrayOf(messageId.toString()))
        removeFromQueue(database, messageId)
    }

    private fun getText(database: SQLiteDatabase, messageId: Long): String? {
        return database.getText("SELECT body FROM messages_fulltext WHERE docid = ?", messageId)
            ?: database.getText("SELECT fulltext FROM messages_fulltext_old WHERE docid = ?", messageId)
    }

    private fun SQLiteDatabase.getText(sql: String, messageId: Long): String? {
        return rawQuery(sql, arrayOf(messageId.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.getStringOrNull(0) else null
        }
    }

    private fun removeFromQueue(database: SQLiteDatabase, messageId: Long) {
        val arguments = arrayOf(messageId.toString())
        database.delete("fulltext_queue", "message_id = ?", arguments)
        database.delete("messages_fulltext_old", "docid = ?", arguments)
    }
}
