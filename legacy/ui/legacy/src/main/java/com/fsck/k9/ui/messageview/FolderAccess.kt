package com.fsck.k9.ui.messageview

import android.content.ContentResolver
import android.content.Intent
import androidx.core.net.toUri
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager

private const val TAG = "FolderAccess"
private const val PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/**
 * Keeps access to folders the user has chosen. Otherwise it can be lost when the app is closed.
 */
internal interface FolderAccess {
    fun keep(folderUri: String)

    /** Does nothing if the folder is the one in the settings. */
    fun release(folderUri: String)
}

internal class PersistedFolderAccess(
    private val contentResolver: ContentResolver,
    private val downloadSettingsPreferenceManager: DownloadSettingsPreferenceManager,
    private val logger: Logger,
) : FolderAccess {
    override fun keep(folderUri: String) = try {
        contentResolver.takePersistableUriPermission(folderUri.toUri(), PERMISSIONS)
    } catch (e: SecurityException) {
        logger.debug(TAG, e) { "Can't keep access to the folder" }
    }

    override fun release(folderUri: String) {
        if (downloadSettingsPreferenceManager.getConfig().folderUri == folderUri) return

        try {
            contentResolver.releasePersistableUriPermission(folderUri.toUri(), PERMISSIONS)
        } catch (e: SecurityException) {
            logger.debug(TAG, e) { "There is no access to the folder" }
        }
    }
}
