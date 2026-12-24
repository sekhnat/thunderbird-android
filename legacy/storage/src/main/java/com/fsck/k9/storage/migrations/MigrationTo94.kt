package com.fsck.k9.storage.migrations

import android.database.sqlite.SQLiteDatabase

/**
 * Adds the `send_at` column to the `outbox_state` table. It is the time a message in the Outbox waits for.
 */
internal class MigrationTo94(private val db: SQLiteDatabase) {
    fun addSendAtColumn() {
        db.execSQL("ALTER TABLE outbox_state ADD send_at INTEGER NOT NULL DEFAULT 0")
    }
}
