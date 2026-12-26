package com.fsck.k9.ui.messageview

import com.eygraber.uri.Uri
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile

/**
 * @property destinationUri What the content of files is written to.
 */
internal class FakeFileSaver(
    override val isDownloadsSupported: Boolean = true,
    private val destinationUri: Uri = Uri.parse("content://document/path"),
) : FileSaver {
    val mimeTypes = mutableListOf<String>()
    val fileNames = mutableListOf<String>()
    var isFolderAvailable = true

    override suspend fun save(
        location: SaveLocation,
        fileName: String,
        mimeType: String,
        writeContent: suspend (destinationUri: Uri) -> Boolean,
    ): Outcome<SavedFile, FileSaveError> {
        if (!isFolderAvailable) return Outcome.Failure(FileSaveError.FolderUnavailable)

        mimeTypes.add(mimeType)
        fileNames.add(fileName)
        return if (writeContent(destinationUri)) {
            Outcome.Success(SavedFile(fileName))
        } else {
            Outcome.Failure(FileSaveError.WriteFailed)
        }
    }

    override suspend fun getFolderName(folder: SaveLocation.Folder): String? = "Folder".takeIf { isFolderAvailable }
}
