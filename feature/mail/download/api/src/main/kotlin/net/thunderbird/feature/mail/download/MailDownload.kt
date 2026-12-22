package net.thunderbird.feature.mail.download

import kotlinx.serialization.Serializable
import net.thunderbird.feature.mail.folder.FolderId

/**
 * The folders the user wants to download, and how far that is.
 */
@Serializable
data class MailDownload(
    val folders: List<Folder>,
    val isMeteredNetworkAllowed: Boolean,
    val status: Status = Status.WAITING,
    val currentFolderId: FolderId? = null,
) {
    val currentFolder: Folder? get() = folders.firstOrNull { it.id == currentFolderId }
    val totalCount: Int get() = folders.sumOf { it.totalCount }
    val processedCount: Int get() = folders.sumOf { it.processedCount }
    val failedCount: Int get() = folders.sumOf { it.failedCount }

    /**
     * @property totalCount The number of messages in the folder. It is `0` as long as it isn't known.
     * @property processedCount The number of messages that are present, or were skipped because they are broken.
     * @property isDone Whether there is nothing left to download.
     * @property isSkipped Whether the folder couldn't be downloaded.
     */
    @Serializable
    data class Folder(
        val id: FolderId,
        val name: String,
        val totalCount: Int = 0,
        val processedCount: Int = 0,
        val failedCount: Int = 0,
        val isDone: Boolean = false,
        val isSkipped: Boolean = false,
    )

    enum class Status {
        /** Waiting for a network connection, or for the system to start the download. */
        WAITING,
        RUNNING,
        PAUSED,
        FINISHED,

        /** Stopped, because there is not enough storage space left. */
        STORAGE_FULL,

        /** Stopped, because the user has to sign in again or there is no secure connection. */
        LOGIN_FAILED,
        ;

        val isActive: Boolean get() = this == WAITING || this == RUNNING
    }
}
