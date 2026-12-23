package net.thunderbird.app.common.feature.mail.outlookimport

import app.k9mail.legacy.mailstore.ListenableMessageStore
import app.k9mail.legacy.mailstore.MessageStoreManager
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.api.FOLDER_DEFAULT_PATH_DELIMITER
import net.thunderbird.feature.mail.outlookimport.ImportedFile

private const val EXTRA_FILE_ID = "outlookFileId"
private const val EXTRA_FILE_NAME = "outlookFileName"
private const val EXTRA_FOLDER_ID = "outlookFolderId"

private const val DELIMITER_REPLACEMENT = "_"

/**
 * Manages the folders containing imported messages. They only exist on this device.
 */
internal class OutlookFolders(
    private val messageStoreManager: MessageStoreManager,
    private val accountManager: LegacyAccountManager,
    private val getRootName: () -> String,
) {
    /**
     * Returns the folder for the messages of a folder in an Outlook file. If it was imported before, the same folder is
     * used again.
     */
    fun getOrCreate(
        accountId: AccountId,
        fileId: String,
        fileName: String,
        outlookFolderId: Int,
        path: List<String>,
    ): FolderId {
        val messageStore = messageStoreManager.getMessageStore(accountId)
        val existingFolders = messageStore.getImportedFolders()
        val existingFolder = existingFolders.find { it.fileId == fileId && it.outlookFolderId == outlookFolderId }
        if (existingFolder != null) return existingFolder.id

        val uniqueFileName = existingFolders.find { it.fileId == fileId }?.fileName
            ?: findUniqueName(fileName, existingFolders.map { it.fileName })
        val delimiter = accountManager.findById(accountId)?.folderPathDelimiter ?: FOLDER_DEFAULT_PATH_DELIMITER
        val name = (listOf(getRootName(), uniqueFileName) + path)
            .joinToString(delimiter) { it.replace(delimiter, DELIMITER_REPLACEMENT) }

        val folderNames = messageStore.getFolders(excludeLocalOnly = false) { it.name }
        return messageStore.createLocalFolder(findUniqueName(name, folderNames)).also { folderId ->
            messageStore.setFolderExtraString(folderId, EXTRA_FILE_NAME, uniqueFileName)
            messageStore.setFolderExtraNumber(folderId, EXTRA_FOLDER_ID, outlookFolderId.toLong())
            messageStore.setFolderExtraString(folderId, EXTRA_FILE_ID, fileId)
        }
    }

    fun getImportedFiles(accountId: AccountId): List<ImportedFile> {
        val messageStore = messageStoreManager.getMessageStore(accountId)
        return messageStore.getImportedFolders()
            .groupBy { it.fileId }
            .map { (fileId, folders) ->
                ImportedFile(
                    id = fileId,
                    name = folders.first().fileName,
                    messageCount = folders.sumOf { messageStore.getMessageCount(it.id) },
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun delete(accountId: AccountId, fileId: String) {
        val messageStore = messageStoreManager.getMessageStore(accountId)
        messageStore.getImportedFolders()
            .filter { it.fileId == fileId }
            .forEach { messageStore.deleteLocalFolder(it.id) }
    }

    private fun ListenableMessageStore.getImportedFolders(): List<ImportedFolder> {
        return getFolders(excludeLocalOnly = false) { folder -> folder.id.takeIf { folder.isLocalOnly } }
            .filterNotNull()
            .mapNotNull { folderId ->
                getFolderExtraString(folderId, EXTRA_FILE_ID)?.let { fileId ->
                    ImportedFolder(
                        id = folderId,
                        fileId = fileId,
                        fileName = getFolderExtraString(folderId, EXTRA_FILE_NAME).orEmpty(),
                        outlookFolderId = getFolderExtraNumber(folderId, EXTRA_FOLDER_ID)?.toInt(),
                    )
                }
            }
    }

    private fun findUniqueName(name: String, existingNames: List<String>): String {
        val normalizedNames = existingNames.mapTo(mutableSetOf()) { it.lowercase() }
        return (sequenceOf(name) + generateSequence(2) { it + 1 }.map { "$name ($it)" })
            .first { it.lowercase() !in normalizedNames }
    }

    private data class ImportedFolder(
        val id: FolderId,
        val fileId: String,
        val fileName: String,
        val outlookFolderId: Int?,
    )
}
