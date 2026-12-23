package net.thunderbird.feature.mail.outlookimport

import net.thunderbird.feature.account.AccountId

/**
 * Provides access to Outlook data files, and to the messages that were imported from them.
 */
interface OutlookImportSource {
    /**
     * Reads the folders of a file. It stays accessible until [releaseFile] is called.
     *
     * @throws OutlookImportException if the file can't be read.
     */
    suspend fun openFile(uri: String): OutlookFile

    fun releaseFile(uri: String)

    /**
     * Saves the messages of all folders that are not done yet. Messages that are already present are not saved again.
     *
     * @throws OutlookImportException if the file can't be read.
     */
    suspend fun importMessages(accountId: AccountId, outlookImport: OutlookImport, listener: OutlookImportListener)

    suspend fun getImportedFiles(accountId: AccountId): List<ImportedFile>

    /**
     * Deletes all messages that were imported from a file.
     */
    suspend fun deleteImportedFile(accountId: AccountId, fileId: String)

    /**
     * The available storage space in bytes.
     */
    fun getFreeSpace(): Long
}

/**
 * @property id Identifies the file, even if it was renamed.
 * @property damagedFolderCount The number of folders that couldn't be read.
 */
data class OutlookFile(
    val id: String,
    val name: String,
    val folders: List<Folder>,
    val damagedFolderCount: Int,
) {
    /**
     * @property path The names of the parent folders, followed by the name of this folder.
     * @property estimatedBytes The storage space that is needed for the messages.
     */
    data class Folder(
        val id: Int,
        val path: List<String>,
        val messageCount: Int,
        val estimatedBytes: Long,
        val isIncludedByDefault: Boolean,
    )
}

data class ImportedFile(
    val id: String,
    val name: String,
    val messageCount: Int,
)

interface OutlookImportListener {
    fun onFolderStarted(folderId: Int, totalCount: Int)

    /**
     * Called before a message is saved. The import is stopped by throwing an exception.
     */
    fun onBeforeMessage()

    fun onMessageProcessed(folderId: Int, result: Result)

    fun onFolderFinished(folderId: Int)

    enum class Result {
        IMPORTED,

        /** The item isn't an email. */
        SKIPPED,
        FAILED,
    }
}

sealed class OutlookImportException(cause: Throwable?) : Exception(cause) {
    /** The file is something else, or damaged so much that nothing can be read. */
    class InvalidFile(cause: Throwable?) : OutlookImportException(cause)

    /** The file was created by a version of Outlook that isn't supported, or it is encrypted. */
    class UnsupportedFile(cause: Throwable?) : OutlookImportException(cause)

    /** The file no longer exists, can't be accessed, or is not the expected one. */
    class FileUnavailable(cause: Throwable?) : OutlookImportException(cause)

    /** The app providing the file doesn't support reading parts of it. */
    class FileNotOnDevice(cause: Throwable?) : OutlookImportException(cause)
}
