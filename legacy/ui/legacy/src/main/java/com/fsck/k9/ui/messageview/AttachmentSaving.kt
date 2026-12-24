package com.fsck.k9.ui.messageview

import com.eygraber.uri.Uri
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.core.preference.download.DownloadLocation
import net.thunderbird.core.preference.download.DownloadSettings

/**
 * @return The folder to save files in, or `null` if the user should be asked.
 */
internal fun DownloadSettings.toSaveLocation(fileSaver: FileSaver): SaveLocation? = when (location) {
    DownloadLocation.Downloads -> SaveLocation.Downloads.takeIf { fileSaver.isDownloadsSupported }
    DownloadLocation.Folder -> folderUri?.let { SaveLocation.Folder(Uri.parse(it)) }
    DownloadLocation.AskEveryTime -> null
}

/**
 * @property isFolderUnavailable `true` if no file could be created at all, so another folder should be used.
 */
internal data class SaveAllResult(
    val savedCount: Int = 0,
    val failedCount: Int = 0,
    val isFolderUnavailable: Boolean = false,
)

/**
 * Saves items one after the other, and continues when saving one of them fails.
 */
internal suspend fun <T> saveAll(
    items: List<T>,
    save: suspend (T) -> Outcome<SavedFile, FileSaveError>,
): SaveAllResult {
    return items.fold(SaveAllResult()) { result, item ->
        when (val outcome = save(item)) {
            is Outcome.Success -> result.copy(savedCount = result.savedCount + 1)

            is Outcome.Failure -> {
                if (outcome.error == FileSaveError.FolderUnavailable && result == SaveAllResult()) {
                    return SaveAllResult(isFolderUnavailable = true)
                }
                result.copy(failedCount = result.failedCount + 1)
            }
        }
    }
}
