package com.fsck.k9.storage.messages

import android.database.sqlite.SQLiteDatabase
import androidx.core.database.getStringOrNull
import net.thunderbird.core.android.common.database.map

fun SQLiteDatabase.readSearchIndex(): List<SearchIndexEntry> {
    return rawQuery(
        "SELECT docid, subject, senders, recipients, body, attachments FROM messages_fulltext ORDER BY docid",
        null,
    ).use { cursor ->
        cursor.map {
            SearchIndexEntry(
                messageId = it.getLong(0),
                subject = it.getStringOrNull(1),
                senders = it.getStringOrNull(2),
                recipients = it.getStringOrNull(3),
                body = it.getStringOrNull(4),
                attachments = it.getStringOrNull(5),
            )
        }
    }
}

/**
 * Prepares a message like the database migration does. Its text is only in the old index.
 */
fun SQLiteDatabase.addToSearchIndexQueue(messageId: Long, text: String? = null, date: Long = 0) {
    execSQL("INSERT INTO fulltext_queue (message_id, date, is_missing) VALUES (?, ?, 1)", arrayOf<Any>(messageId, date))
    if (text != null) {
        execSQL("INSERT INTO messages_fulltext_old (docid, fulltext) VALUES (?, ?)", arrayOf<Any>(messageId, text))
    }
}

fun SQLiteDatabase.readSearchIndexQueue(): List<Long> = readIds("SELECT message_id FROM fulltext_queue")

fun SQLiteDatabase.readOldSearchIndex(): List<Long> = readIds("SELECT docid FROM messages_fulltext_old")

private fun SQLiteDatabase.readIds(sql: String): List<Long> {
    return rawQuery(sql, null).use { cursor -> cursor.map { it.getLong(0) } }
}
