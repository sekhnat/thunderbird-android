package com.fsck.k9.storage.messages

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.fsck.k9.storage.RobolectricTest
import org.junit.Test

class FolderContentOperationsTest : RobolectricTest() {
    private val sqliteDatabase = createDatabase()
    private val folderContentOperations = FolderContentOperations(createLockableDatabaseMock(sqliteDatabase))

    @Test
    fun `get server IDs of all messages in a folder, oldest first`() {
        sqliteDatabase.createMessage(folderId = 1, uid = "new", internalDate = 3)
        sqliteDatabase.createMessage(folderId = 1, uid = "K9LOCAL:1", internalDate = 2)
        sqliteDatabase.createMessage(folderId = 1, uid = "old", internalDate = 1)
        sqliteDatabase.createMessage(folderId = 1, uid = "deleted", deleted = true)
        sqliteDatabase.createMessage(folderId = 1, uid = "empty", empty = true)
        sqliteDatabase.createMessage(folderId = 2, uid = "other folder")

        val result = folderContentOperations.getAllMessageServerIds(folderId = 1)

        assertThat(result).isEqualTo(listOf("old", "K9LOCAL:1", "new"))
    }

    @Test
    fun `get number and size of the messages in folders`() {
        // Arrange
        repeat(2) { index ->
            val rootId = sqliteDatabase.createMessagePart(decodedBodySize = null)
            sqliteDatabase.createMessagePart(root = rootId, parent = rootId, decodedBodySize = 100)
            sqliteDatabase.createMessagePart(root = rootId, parent = rootId, decodedBodySize = 5)
            sqliteDatabase.createMessage(folderId = 1, uid = "uid$index", messagePartId = rootId)
        }
        sqliteDatabase.createMessage(folderId = 2, uid = "without parts")
        sqliteDatabase.createMessage(folderId = 3, uid = "deleted", deleted = true)

        // Act
        val result = folderContentOperations.getFolderContents { folderId, count, size ->
            Triple(folderId, count, size)
        }

        // Assert
        assertThat(result).isEqualTo(listOf(Triple(1L, 2, 210L), Triple(2L, 1, 0L)))
    }
}
