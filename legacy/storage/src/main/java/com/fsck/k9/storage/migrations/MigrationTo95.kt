package com.fsck.k9.storage.migrations

import android.database.sqlite.SQLiteDatabase

/**
 * Adds the `importance` column to the `messages` table: -1 (low), 0 (normal), or 1 (high).
 *
 * The importance of existing messages is read from their headers as far as they were downloaded.
 */
internal class MigrationTo95(private val db: SQLiteDatabase) {
    fun addImportanceColumn() {
        db.execSQL("ALTER TABLE messages ADD importance INTEGER NOT NULL DEFAULT 0")

        setImportance(value = -1, "Importance: low", "X-Priority: 5", "X-Priority: 4")
        setImportance(value = 1, "Importance: high", "X-Priority: 1", "X-Priority: 2")
    }

    /**
     * `LIKE` ignores the case. The headers are stored as BLOB, separated by line breaks.
     */
    private fun setImportance(value: Int, vararg headers: String) {
        val condition = headers.joinToString(separator = " OR ") {
            "char(10) || CAST(header AS TEXT) LIKE '%' || char(10) || '$it%'"
        }
        db.execSQL(
            "UPDATE messages SET importance = $value " +
                "WHERE message_part_id IN (SELECT id FROM message_parts WHERE root = id AND ($condition))",
        )
    }
}
