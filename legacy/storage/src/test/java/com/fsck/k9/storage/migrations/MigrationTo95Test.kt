package com.fsck.k9.storage.migrations

import android.database.sqlite.SQLiteDatabase
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTo95Test {
    private val database = SQLiteDatabase.create(null).apply {
        execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY, message_part_id INTEGER, subject TEXT)")
        execSQL("CREATE TABLE message_parts (id INTEGER PRIMARY KEY, root INTEGER, header TEXT)")
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `should read the importance of existing messages from their headers`() {
        // Arrange
        val expected = mapOf(
            createMessage("Importance: high\r\nTo: me\r\n\r\n") to 1,
            createMessage("Subject: Test\r\nimportance: High\r\n\r\n") to 1,
            createMessage("Subject: Test\r\nX-Priority: 1 (Highest)\r\n\r\n") to 1,
            createMessage("Subject: Test\r\nImportance: low\r\n\r\n") to -1,
            createMessage("Subject: Test\r\nX-Priority: 5\r\n\r\n") to -1,
            createMessage("Subject: Test\r\nX-Priority: 3\r\nImportance: normal\r\n\r\n") to 0,
            createMessage("Subject: Importance: high\r\n\r\n") to 0,
            createMessage(null) to 0,
        )
        database.execSQL("INSERT INTO messages (subject) VALUES ('empty')")

        // Act
        MigrationTo95(database).addImportanceColumn()

        // Assert
        val result = database.rawQuery("SELECT id, importance FROM messages WHERE subject = 'Test'", null)
            .use { cursor ->
                buildMap { while (cursor.moveToNext()) put(cursor.getLong(0), cursor.getInt(1)) }
            }
        assertThat(result).isEqualTo(expected)
    }

    private fun createMessage(header: String?): Long {
        val statement = database.compileStatement("INSERT INTO message_parts (header) VALUES (?)")
        // The app stores headers as BLOB in the TEXT column
        if (header != null) statement.bindBlob(1, header.toByteArray()) else statement.bindNull(1)
        val messagePartId = statement.executeInsert()
        database.execSQL("UPDATE message_parts SET root = id")
        database.execSQL("INSERT INTO messages (message_part_id, subject) VALUES ($messagePartId, 'Test')")
        return database.compileStatement("SELECT MAX(id) FROM messages").simpleQueryForLong()
    }
}
