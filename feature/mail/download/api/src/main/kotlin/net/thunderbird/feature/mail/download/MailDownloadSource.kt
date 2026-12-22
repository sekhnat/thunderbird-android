package net.thunderbird.feature.mail.download

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Provides access to the messages on the server.
 */
interface MailDownloadSource {
    suspend fun getFolders(accountId: AccountId): DownloadableFolders

    /**
     * @throws MailDownloadException if there is a problem with the connection or the folder.
     */
    suspend fun getFolderSize(accountId: AccountId, folderId: FolderId): FolderSize

    /**
     * Downloads all messages that are not present yet.
     *
     * @throws MailDownloadException if there is a problem with the connection or the folder.
     */
    suspend fun downloadFolder(accountId: AccountId, folderId: FolderId, listener: FolderDownloadListener)

    /**
     * The available storage space in bytes.
     */
    fun getFreeSpace(): Long
}

/**
 * @property hasFolderWithAllMessages Whether one of the folders contains the messages of the others as well.
 */
data class DownloadableFolders(
    val folders: List<Folder>,
    val hasFolderWithAllMessages: Boolean,
) {
    data class Folder(
        val id: FolderId,
        val name: String,
        val isIncludedByDefault: Boolean,
    )
}

data class FolderSize(
    val messageCount: Int,
    val estimatedBytes: Long,
)

interface FolderDownloadListener {
    fun onStarted(totalCount: Int, presentCount: Int)

    /**
     * Called before some messages are downloaded. The download is stopped by throwing an exception.
     */
    fun onBeforeBatch()

    fun onMessageProcessed(isSuccessful: Boolean)
}

sealed class MailDownloadException(cause: Throwable?) : Exception(cause) {
    /** The server can't be reached. It makes sense to try again later. */
    class ConnectionFailed(cause: Throwable?) : MailDownloadException(cause)

    /** The user has to do something before the server can be used. */
    class LoginFailed(cause: Throwable?) : MailDownloadException(cause)

    /** This folder can't be downloaded, e.g. because it no longer exists. */
    class FolderFailed(cause: Throwable?) : MailDownloadException(cause)
}
