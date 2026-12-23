package com.fsck.k9.storage.messages

import android.database.sqlite.SQLiteDatabase
import com.fsck.k9.mailstore.LockableDatabase

internal class DeleteFolderOperations(
    private val lockableDatabase: LockableDatabase,
    private val attachmentFileManager: AttachmentFileManager,
) {
    fun deleteFolders(folderServerIds: List<String>) {
        lockableDatabase.execute(true) { db ->
            for (folderServerId in folderServerIds) {
                db.deleteFolders(selection = "folders.server_id = ?", argument = folderServerId)
            }
        }
    }

    /**
     * Delete a folder that only exists on this device. Folders that also exist on the server are ignored.
     */
    fun deleteLocalFolder(folderId: Long) {
        lockableDatabase.execute(true) { db ->
            db.deleteFolders(
                selection = "folders.id = ? AND folders.local_only = 1",
                argument = folderId.toString(),
            )
        }
    }

    private fun SQLiteDatabase.deleteFolders(selection: String, argument: String) {
        deleteMessagePartFiles(selection, argument)
        delete("folders", selection, arrayOf(argument))
    }

    private fun SQLiteDatabase.deleteMessagePartFiles(selection: String, argument: String) {
        rawQuery(
            """
SELECT message_parts.id 
FROM folders 
JOIN messages ON (messages.folder_id = folders.id) 
JOIN message_parts ON (
  message_parts.root = messages.message_part_id 
  AND 
  message_parts.data_location = $DATA_LOCATION_ON_DISK
) 
WHERE $selection
            """,
            arrayOf(argument),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val messagePartId = cursor.getLong(0)
                attachmentFileManager.deleteFile(messagePartId)
            }
        }
    }
}
