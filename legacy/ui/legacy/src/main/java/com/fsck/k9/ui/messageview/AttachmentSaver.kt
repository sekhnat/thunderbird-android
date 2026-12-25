package com.fsck.k9.ui.messageview

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import com.eygraber.uri.toKmpUri
import com.fsck.k9.mailstore.AttachmentViewInfo
import com.fsck.k9.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.android.common.activity.CreateDocumentResultContract
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager
import net.thunderbird.feature.mail.message.reader.api.R as MessageReaderR

/**
 * Saves attachments in the folder from the settings, or lets the user choose where to save them.
 *
 * @param chooseFile Asks for the location of a single file. The result is passed to [onFileChosen].
 * @param chooseFolder Asks for the folder for several files. The result is passed to [onFolderChosen].
 */
internal class AttachmentSaver(
    private val context: Context,
    private val scope: CoroutineScope,
    private val fileSaver: FileSaver,
    private val downloadSettingsPreferenceManager: DownloadSettingsPreferenceManager,
    private val createController: (AttachmentViewInfo) -> AttachmentController,
    private val chooseFile: (CreateDocumentResultContract.Input) -> Unit,
    private val chooseFolder: () -> Unit,
) {
    private var currentAttachment: AttachmentViewInfo? = null

    /** The folder from the settings, or `null` if the user should be asked. */
    val defaultLocation: SaveLocation?
        get() = downloadSettingsPreferenceManager.getConfig().toSaveLocation(fileSaver)

    fun save(attachment: AttachmentViewInfo) {
        val location = defaultLocation
        if (location == null) {
            chooseFileForAttachment(attachment)
            return
        }

        scope.launch {
            val outcome = createController(attachment).saveAttachment(fileSaver, location, getFileName(attachment))
            showResult(outcome, location, chooseFile = { chooseFileForAttachment(attachment) })
        }
    }

    fun saveAll(attachments: List<AttachmentViewInfo>) {
        val location = defaultLocation
        if (location == null) startActivitySafely(chooseFolder) else saveAll(attachments, location)
    }

    fun onFileChosen(uri: Uri) {
        currentAttachment?.let { createController(it).saveAttachmentTo(scope, uri) }
    }

    fun onFolderChosen(uri: Uri, attachments: List<AttachmentViewInfo>) {
        saveAll(attachments, SaveLocation.Folder(uri.toKmpUri()))
    }

    private fun saveAll(attachments: List<AttachmentViewInfo>, location: SaveLocation) {
        val savedAttachments = attachments.filter { !it.inlineAttachment }
        scope.launch {
            val result = saveAll(savedAttachments) { attachment ->
                createController(attachment).saveAttachment(fileSaver, location, getFileName(attachment))
            }

            if (result.isFolderUnavailable) {
                showToast(context.getString(R.string.message_view_save_folder_unavailable))
                startActivitySafely(chooseFolder)
            } else {
                showToast(context.resources.getSaveAllMessage(result, getFolderName(location)))
            }
        }
    }

    /**
     * @param chooseFile Lets the user choose where to save the file if the folder isn't available.
     */
    suspend fun showResult(
        outcome: Outcome<SavedFile, FileSaveError>,
        location: SaveLocation,
        chooseFile: () -> Unit,
    ) {
        when (outcome) {
            is Outcome.Success -> showToast(
                context.getString(R.string.message_view_file_saved, getFolderName(location), outcome.data.name),
            )

            is Outcome.Failure -> when (outcome.error) {
                FileSaveError.FolderUnavailable -> {
                    showToast(context.getString(R.string.message_view_save_folder_unavailable))
                    chooseFile()
                }

                FileSaveError.WriteFailed -> {
                    showToast(context.getString(R.string.message_view_status_attachment_not_saved))
                }
            }
        }
    }

    private fun chooseFileForAttachment(attachment: AttachmentViewInfo) {
        currentAttachment = attachment
        val mimeType = requireNotNull(attachment.mimeType) { "Attachment doesn't have a MIME type" }
        val input = CreateDocumentResultContract.Input(
            title = getFileName(attachment),
            mimeType = getSaveAttachmentMimeType(attachment.displayName, mimeType),
        )
        startActivitySafely { chooseFile(input) }
    }

    private fun startActivitySafely(startActivity: () -> Unit) = try {
        startActivity()
    } catch (_: ActivityNotFoundException) {
        showToast(context.getString(R.string.error_activity_not_found))
    }

    private fun getFileName(attachment: AttachmentViewInfo): String {
        return attachment.displayName ?: context.getString(MessageReaderR.string.unnamed_attachment_title)
    }

    private suspend fun getFolderName(location: SaveLocation): String = when (location) {
        SaveLocation.Downloads -> context.getString(R.string.downloads_folder_name)

        is SaveLocation.Folder -> {
            fileSaver.getFolderName(location) ?: context.getString(R.string.chosen_folder_name)
        }
    }

    private fun showToast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

private fun Resources.getSaveAllMessage(result: SaveAllResult, folderName: String): String {
    val savedMessage = getQuantityString(
        R.plurals.message_view_files_saved,
        result.savedCount,
        result.savedCount,
        folderName,
    )
    return if (result.failedCount == 0) {
        savedMessage
    } else {
        val failedMessage = getQuantityString(
            R.plurals.message_view_files_not_saved,
            result.failedCount,
            result.failedCount,
        )
        if (result.savedCount == 0) failedMessage else "$savedMessage\n$failedMessage"
    }
}
