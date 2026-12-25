package net.thunderbird.feature.mail.outlookexport

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Provides access to the messages of an account, and writes them to Outlook data files.
 */
interface OutlookExportSource {
    /**
     * Returns the folders that contain messages.
     */
    suspend fun getFolders(accountId: AccountId): List<ExportableFolder>

    fun suggestFileName(accountId: AccountId): String

    /**
     * Makes sure the file can still be written after the app was restarted.
     */
    fun keepAccess(uri: String)

    fun releaseFile(uri: String)

    fun deleteFile(uri: String)

    /**
     * Downloads missing parts of messages. If that fails for some of them, the others are still completed.
     */
    suspend fun completeMessages(accountId: AccountId, folderIds: List<FolderId>, listener: CompletionListener)

    /**
     * Writes a new file with the messages. An existing one is replaced.
     *
     * @throws OutlookExportException if the file can't be written.
     */
    suspend fun exportMessages(accountId: AccountId, outlookExport: OutlookExport, listener: ExportListener)

    /**
     * @property incompleteCount The number of messages with missing parts.
     * @property estimatedBytes The space the messages need in the file.
     */
    data class ExportableFolder(
        val id: FolderId,
        val name: String,
        val messageCount: Int,
        val incompleteCount: Int,
        val estimatedBytes: Long,
        val isIncludedByDefault: Boolean,
    )

    interface CompletionListener {
        fun onStarted(totalCount: Int)

        fun onMessageProcessed()
    }

    interface ExportListener {
        fun onStarted(totalCount: Int)

        fun onFolderStarted(name: String)

        fun onMessageProcessed(result: Result)
    }

    enum class Result {
        EXPORTED,

        /** Some of the contents are missing. */
        INCOMPLETE,
        FAILED,
    }
}

sealed class OutlookExportException(cause: Throwable?) : Exception(cause) {
    /** There is not enough storage space, or the file is too large for the storage. */
    class StorageFull(cause: Throwable?) : OutlookExportException(cause)

    /** The file can't be written, for example because it isn't stored on the device. */
    class FileUnavailable(cause: Throwable?) : OutlookExportException(cause)
}
