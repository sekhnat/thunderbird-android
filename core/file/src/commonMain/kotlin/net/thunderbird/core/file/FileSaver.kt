package net.thunderbird.core.file

import com.eygraber.uri.Uri
import net.thunderbird.components.core.outcome.Outcome

/**
 * Creates files in a folder that is visible to the user. Existing files are never replaced.
 */
interface FileSaver {
    /** Whether [SaveLocation.Downloads] can be used on this device. */
    val isDownloadsSupported: Boolean

    /**
     * Creates a file and deletes it again if its content can't be written.
     *
     * This continues when the coroutine is cancelled, so there are no incomplete files.
     *
     * @param fileName The name for the file. It can be from an untrusted source. The file gets a similar name if this
     *   one is not possible, or if there is already a file with that name.
     * @param writeContent Writes the content to the URI it is called with, and returns whether that was successful.
     */
    suspend fun save(
        location: SaveLocation,
        fileName: String,
        mimeType: String,
        writeContent: suspend (destinationUri: Uri) -> Boolean,
    ): Outcome<SavedFile, FileSaveError>

    /**
     * @return The name to display for a folder, or `null` if the folder isn't available.
     */
    suspend fun getFolderName(folder: SaveLocation.Folder): String?
}

sealed interface SaveLocation {
    /** The public folder for downloads of the device. */
    data object Downloads : SaveLocation

    /** A folder the user has given access to. */
    data class Folder(val uri: Uri) : SaveLocation
}

/**
 * @property name The name of the file, which can be different from the requested name.
 */
data class SavedFile(val name: String)

enum class FileSaveError {
    /** No file can be created in the folder, e.g. because it was deleted. */
    FolderUnavailable,

    /** The content of the file couldn't be written. */
    WriteFailed,
}
