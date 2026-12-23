package net.thunderbird.feature.mail.outlookimport

import kotlinx.serialization.Serializable

/**
 * The folders the user wants to import from an Outlook data file, and how far that is.
 *
 * @property fileId Identifies the file, even if it was renamed.
 */
@Serializable
data class OutlookImport(
    val fileUri: String,
    val fileId: String,
    val fileName: String,
    val folders: List<Folder>,
    val status: Status = Status.WAITING,
    val currentFolderId: Int? = null,
) {
    val currentFolder: Folder? get() = folders.firstOrNull { it.id == currentFolderId }
    val totalCount: Int get() = folders.sumOf { it.totalCount }
    val processedCount: Int get() = folders.sumOf { it.processedCount }
    val skippedCount: Int get() = folders.sumOf { it.skippedCount }
    val failedCount: Int get() = folders.sumOf { it.failedCount }
    val importedCount: Int get() = processedCount - skippedCount - failedCount

    /**
     * @property path The names of the parent folders, followed by the name of this folder.
     * @property processedCount The number of items that were looked at, including the skipped and failed ones.
     * @property skippedCount The number of items that aren't emails.
     * @property failedCount The number of items that couldn't be imported.
     */
    @Serializable
    data class Folder(
        val id: Int,
        val path: List<String>,
        val totalCount: Int,
        val processedCount: Int = 0,
        val skippedCount: Int = 0,
        val failedCount: Int = 0,
        val isDone: Boolean = false,
    )

    enum class Status {
        /** Waiting for the system to start the import. */
        WAITING,
        RUNNING,
        PAUSED,
        FINISHED,

        /** Stopped, because there is not enough storage space left. */
        STORAGE_FULL,

        /** Stopped, because the file was moved, deleted or changed. */
        FILE_UNAVAILABLE,
        ;

        val isActive: Boolean get() = this == WAITING || this == RUNNING
    }
}
