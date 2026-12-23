package com.fsck.k9.storage.messages

import android.content.ContentValues
import app.k9mail.legacy.mailstore.CreateFolderInfo
import app.k9mail.legacy.mailstore.MoreMessages
import com.fsck.k9.mail.FolderType
import com.fsck.k9.mailstore.LockableDatabase
import com.fsck.k9.mailstore.toDatabaseFolderType
import net.thunderbird.feature.account.AccountId

internal class CreateFolderOperations(
    private val lockableDatabase: LockableDatabase,
    private val accountId: AccountId,
) {
    fun createLocalFolder(name: String): Long {
        return lockableDatabase.execute(true) { db ->
            val values = ContentValues().apply {
                put("name", name)
                putNull("server_id")
                put("local_only", true)
                put("type", FolderType.REGULAR.toDatabaseFolderType())
                put("visible_limit", 0)
                put("more_messages", MoreMessages.FALSE.databaseName)
                put("visible", true)
                put("sync_enabled", false)
                put("push_enabled", false)
                put("notifications_enabled", false)
                put("account_id", accountId.toString())
            }

            db.insertOrThrow("folders", null, values)
        }
    }

    fun createFolders(folders: List<CreateFolderInfo>): Set<Long> = buildSet {
        lockableDatabase.execute(true) { db ->
            for (folder in folders) {
                val folderSettings = folder.settings
                val values = ContentValues().apply {
                    put("name", folder.name.replace("\\[(Gmail|Google Mail)]/".toRegex(), ""))
                    put("visible_limit", folderSettings.visibleLimit)
                    put("top_group", folderSettings.inTopGroup)
                    put("sync_enabled", folderSettings.isSyncEnabled)
                    put("push_enabled", folderSettings.isPushEnabled)
                    put("visible", folderSettings.isVisible)
                    put("notifications_enabled", folderSettings.isNotificationsEnabled)
                    put("server_id", folder.serverId)
                    put("local_only", false)
                    put("type", folder.type.toDatabaseFolderType())
                    put("account_id", accountId.toString())
                }

                db.insert("folders", null, values)
                    .takeIf { it != -1L }
                    ?.let(::add)
            }
        }
    }
}
