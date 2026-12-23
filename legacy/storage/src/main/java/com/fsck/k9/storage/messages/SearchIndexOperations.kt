package com.fsck.k9.storage.messages

import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import app.k9mail.legacy.mailstore.SearchIndexState
import com.fsck.k9.mailstore.LockableDatabase
import net.thunderbird.core.android.common.database.getIntOrThrow
import net.thunderbird.core.android.common.database.getLongOrThrow
import net.thunderbird.core.android.common.database.getStringOrNull

/** Also used by the database migration that creates the queue. */
private const val EXTRA_QUEUE_TOTAL = "searchIndexQueueTotal"

private const val INDEXED_MESSAGES = "empty = 0 AND message_part_id IS NOT NULL"

/**
 * Adds all messages to the search index, again.
 */
internal class SearchIndexOperations(private val lockableDatabase: LockableDatabase) {
    private val entryOperations = SearchIndexEntryOperations()

    fun getState(): SearchIndexState {
        return lockableDatabase.execute(false) { database ->
            val queuedCount = database.count("fulltext_queue")
            SearchIndexState(
                messageCount = database.count("messages", INDEXED_MESSAGES),
                missingCount = database.count("fulltext_queue", "is_missing = 1"),
                queuedCount = queuedCount,
                queueTotal = database.getQueueTotal().coerceAtLeast(queuedCount),
            )
        }
    }

    fun queueAllMessages() {
        lockableDatabase.execute(true) { database ->
            database.execSQL(
                "INSERT OR IGNORE INTO fulltext_queue (message_id, date, is_missing) " +
                    "SELECT id, date, 0 FROM messages WHERE $INDEXED_MESSAGES",
            )
            database.execSQL(
                "INSERT OR REPLACE INTO account_extra_values (name, value_integer) " +
                    "SELECT '$EXTRA_QUEUE_TOTAL', COUNT(*) FROM fulltext_queue",
            )
        }
    }

    /**
     * Keeps the messages that aren't in the index yet, because they can only be found while they are in the queue.
     */
    fun clearQueue() {
        lockableDatabase.execute(false) { database ->
            database.delete("fulltext_queue", "is_missing = 0", null)
        }
    }

    /**
     * Returns the newest messages first.
     */
    fun getQueuedMessages(limit: Int): List<QueuedSearchIndexMessage> {
        return lockableDatabase.execute(false) { database ->
            database.rawQuery(
                """
SELECT messages.id AS id, folder_id, uid, is_missing
FROM fulltext_queue
JOIN messages ON (messages.id = fulltext_queue.message_id)
ORDER BY fulltext_queue.date DESC
LIMIT $limit
                """,
                null,
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            QueuedSearchIndexMessage(
                                messageId = cursor.getLongOrThrow("id"),
                                folderId = cursor.getLongOrThrow("folder_id"),
                                messageServerId = cursor.getStringOrNull("uid").orEmpty(),
                                isMissing = cursor.getIntOrThrow("is_missing") == 1,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * @param texts The text for each message ID, or `null` to keep the text that was indexed before.
     */
    fun indexQueuedMessages(texts: Map<Long, String?>) {
        lockableDatabase.execute(true) { database ->
            // The database is smaller and writing to it is faster if entries are added in this order.
            for ((messageId, text) in texts.toSortedMap()) {
                // The message might have been changed or deleted in the meantime. Then the index is up to date.
                if (database.count("fulltext_queue", "message_id = $messageId") > 0) {
                    entryOperations.createOrReplaceEntry(database, messageId, text)
                }
            }
        }
    }

    private fun SQLiteDatabase.count(table: String, selection: String? = null): Int {
        return DatabaseUtils.queryNumEntries(this, table, selection).toInt()
    }

    private fun SQLiteDatabase.getQueueTotal(): Int {
        return rawQuery(
            "SELECT value_integer FROM account_extra_values WHERE name = ?",
            arrayOf(EXTRA_QUEUE_TOTAL),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}

internal data class QueuedSearchIndexMessage(
    val messageId: Long,
    val folderId: Long,
    val messageServerId: String,
    val isMissing: Boolean,
)
