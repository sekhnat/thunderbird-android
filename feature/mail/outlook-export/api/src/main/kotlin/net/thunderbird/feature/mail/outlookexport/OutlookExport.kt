package net.thunderbird.feature.mail.outlookexport

import kotlinx.serialization.Serializable
import net.thunderbird.feature.mail.folder.FolderId

/**
 * The folders the user wants to export to an Outlook data file, and how far that is.
 *
 * @property isCompletingMessages Whether missing parts of messages are downloaded before exporting them.
 * @property totalCount The number of messages that are downloaded or exported, depending on the [status].
 * @property processedCount The number of messages that were looked at, including the failed ones.
 * @property incompleteCount The number of messages that were exported without some of their contents.
 * @property failedCount The number of messages that couldn't be exported.
 * @property attemptCount How often the export was started. It can't be continued after the system stopped it.
 */
@Serializable
data class OutlookExport(
    val fileUri: String,
    val folderIds: List<FolderId>,
    val isCompletingMessages: Boolean,
    val status: Status = Status.WAITING,
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val incompleteCount: Int = 0,
    val failedCount: Int = 0,
    val currentFolder: String? = null,
    val attemptCount: Int = 0,
) {
    val exportedCount: Int get() = processedCount - failedCount

    enum class Status {
        /** Waiting for the system to start the export. */
        WAITING,

        /** Downloading missing parts of messages. */
        DOWNLOADING,
        RUNNING,
        FINISHED,

        /** Stopped, because there is not enough storage space, or the file is too large for the storage. */
        STORAGE_FULL,

        /** Stopped, because the file can't be written. */
        FILE_UNAVAILABLE,

        /** The system stopped the export too often. */
        INTERRUPTED,
        ;

        val isActive: Boolean get() = this == WAITING || this == DOWNLOADING || this == RUNNING
    }
}
