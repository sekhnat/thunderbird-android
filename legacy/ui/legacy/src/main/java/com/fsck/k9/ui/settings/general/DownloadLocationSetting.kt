package com.fsck.k9.ui.settings.general

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.eygraber.uri.toKmpUri
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.preference.download.DownloadLocation
import net.thunderbird.core.preference.download.DownloadSettings
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager

private const val FOLDER_PERMISSIONS =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/**
 * Changes where files are saved, and keeps access to the folder that is in use.
 */
internal class DownloadLocationSetting(
    private val contentResolver: ContentResolver,
    private val preferenceManager: DownloadSettingsPreferenceManager,
    private val fileSaver: FileSaver,
) {
    val availableLocations: List<DownloadLocation>
        get() = DownloadLocation.entries.filter { it != DownloadLocation.Downloads || fileSaver.isDownloadsSupported }

    /**
     * The location in use, which can be different from the stored one if that isn't supported.
     */
    val location: DownloadLocation
        get() = preferenceManager.getConfig().location.takeIf { it in availableLocations }
            ?: DownloadLocation.AskEveryTime

    val folderUri: Uri?
        get() = preferenceManager.getConfig().folderUri?.toUri()

    /**
     * @return The name of the folder in use, or `null` if it isn't available.
     */
    suspend fun getFolderName(): String? {
        return folderUri?.let { fileSaver.getFolderName(SaveLocation.Folder(it.toKmpUri())) }
    }

    fun useDownloads() = save(DownloadSettings(DownloadLocation.Downloads))

    fun askEveryTime() = save(DownloadSettings(DownloadLocation.AskEveryTime))

    fun useFolder(folderUri: Uri) {
        contentResolver.takePersistableUriPermission(folderUri, FOLDER_PERMISSIONS)
        save(DownloadSettings(DownloadLocation.Folder, folderUri.toString()))
    }

    private fun save(settings: DownloadSettings) {
        val oldFolderUri = folderUri
        preferenceManager.save(settings)

        val isOldFolderAccessible = contentResolver.persistedUriPermissions.any { it.uri == oldFolderUri }
        if (oldFolderUri != null && oldFolderUri != folderUri && isOldFolderAccessible) {
            contentResolver.releasePersistableUriPermission(oldFolderUri, FOLDER_PERMISSIONS)
        }
    }
}
