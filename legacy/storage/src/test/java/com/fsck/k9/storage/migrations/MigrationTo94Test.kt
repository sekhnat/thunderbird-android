package com.fsck.k9.storage.migrations

import android.database.sqlite.SQLiteDatabase
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTo94Test {
    private val database = SQLiteDatabase.create(null).apply {
        execSQL(
            "CREATE TABLE outbox_state (" +
                "message_id INTEGER PRIMARY KEY NOT NULL," +
                "send_state TEXT," +
                "number_of_send_attempts INTEGER DEFAULT 0," +
                "error_timestamp INTEGER DEFAULT 0," +
                "error TEXT)",
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `messages in the Outbox should be kept and not wait`() {
        // Arrange
        database.execSQL("INSERT INTO outbox_state VALUES (42, 'error', 3, 123, 'Sending failed')")

        // Act
        MigrationTo94(database).addSendAtColumn()

        // Assert
        database.rawQuery("SELECT * FROM outbox_state", null).use { cursor ->
            assertThat(cursor.count).isEqualTo(1)
            cursor.moveToFirst()
            val row = cursor.columnNames.associateWith { cursor.getString(cursor.getColumnIndexOrThrow(it)) }
            assertThat(row).isEqualTo(
                mapOf(
                    "message_id" to "42",
                    "send_state" to "error",
                    "number_of_send_attempts" to "3",
                    "error_timestamp" to "123",
                    "error" to "Sending failed",
                    "send_at" to "0",
                ),
            )
        }
    }
}
