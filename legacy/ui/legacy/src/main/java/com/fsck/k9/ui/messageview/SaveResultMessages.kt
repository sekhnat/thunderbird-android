package com.fsck.k9.ui.messageview

import android.content.res.Resources
import com.fsck.k9.ui.R
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile

/**
 * Creates the messages that tell the user where files were saved.
 */
internal class SaveResultMessages(
    private val resources: Resources,
    private val fileSaver: FileSaver,
) {
    suspend fun getMessage(file: SavedFile, location: SaveLocation): String {
        return resources.getString(R.string.message_view_file_saved, getFolderName(location), file.name)
    }

    suspend fun getMessage(result: SaveAllResult, location: SaveLocation): String {
        val savedMessage = resources.getQuantityString(
            R.plurals.message_view_files_saved,
            result.savedCount,
            result.savedCount,
            getFolderName(location),
        )
        return if (result.failedCount == 0) {
            savedMessage
        } else {
            val failedMessage = getFailedMessage(result.failedCount)
            if (result.savedCount == 0) failedMessage else "$savedMessage\n$failedMessage"
        }
    }

    fun getFailedMessage(failedCount: Int): String {
        return resources.getQuantityString(R.plurals.message_view_files_not_saved, failedCount, failedCount)
    }

    private suspend fun getFolderName(location: SaveLocation): String = when (location) {
        SaveLocation.Downloads -> resources.getString(R.string.downloads_folder_name)

        is SaveLocation.Folder -> {
            fileSaver.getFolderName(location) ?: resources.getString(R.string.chosen_folder_name)
        }
    }
}
