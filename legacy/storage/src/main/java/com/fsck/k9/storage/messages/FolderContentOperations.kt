package com.fsck.k9.storage.messages

import com.fsck.k9.mailstore.LockableDatabase

/**
 * Provides information about everything a folder contains, including messages that only exist on this device.
 */
internal class FolderContentOperations(private val lockableDatabase: LockableDatabase) {
    fun getAllMessageServerIds(folderId: Long): List<String> {
        return lockableDatabase.execute(false) { database ->
            database.rawQuery(
                "SELECT uid FROM messages WHERE empty = 0 AND deleted = 0 AND folder_id = ? ORDER BY internal_date",
                arrayOf(folderId.toString()),
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(cursor.getString(0))
                    }
                }
            }
        }
    }

    fun <T> getFolderContents(createResult: (folderId: Long, messageCount: Int, size: Long) -> T): List<T> {
        return lockableDatabase.execute(false) { database ->
            database.rawQuery(
                "SELECT folder_id, COUNT(DISTINCT messages.id), TOTAL(decoded_body_size) FROM messages" +
                    " LEFT JOIN message_parts ON root = message_part_id" +
                    " WHERE empty = 0 AND deleted = 0 GROUP BY folder_id",
                null,
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(createResult(cursor.getLong(0), cursor.getInt(1), cursor.getLong(2)))
                    }
                }
            }
        }
    }
}
