package com.fsck.k9.ui.messageview

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.WorkerThread
import app.k9mail.legacy.message.controller.SimpleMessagingListener
import com.eygraber.uri.toAndroidUri
import com.fsck.k9.helper.MimeTypeUtil
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Part
import com.fsck.k9.mailstore.AttachmentViewInfo
import com.fsck.k9.provider.AttachmentTempFileProvider
import com.fsck.k9.ui.R
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.messagefile.MessageFileLauncher
import org.apache.commons.io.IOUtils

private const val TAG = "AttachmentController"

class AttachmentController internal constructor(
    private val context: Context,
    private val controller: AttachmentLoadingController,
    private val attachmentDisplayController: AttachmentDisplayController,
    private val attachment: AttachmentViewInfo,
    private val messageFileLauncher: MessageFileLauncher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logger: Logger
) {
    private val viewIntentFinder: ViewIntentFinder = ViewIntentFinder(context)

    fun viewAttachment(scope: CoroutineScope) {
        scope.launch {
            if (!attachment.isContentAvailable) {
                val success = downloadAttachment()
                if (success) {
                    attachmentDisplayController.refreshAttachmentThumbnail(attachment)
                    viewLocalAttachment()
                }
            } else {
                viewLocalAttachment()
            }
        }
    }

    fun saveAttachmentTo(scope: CoroutineScope, documentUri: Uri?) {
        if (documentUri == null) return

        scope.launch {
            if (!attachment.isContentAvailable) {
                val success = downloadAttachment()
                if (success) {
                    attachmentDisplayController.refreshAttachmentThumbnail(attachment)
                    saveLocalAttachmentTo(documentUri)
                }
            } else {
                saveLocalAttachmentTo(documentUri)
            }
        }
    }

    /**
     * Saves the attachment as a new file.
     */
    suspend fun saveAttachment(
        fileSaver: FileSaver,
        location: SaveLocation,
        fileName: String,
    ): Outcome<SavedFile, FileSaveError> {
        if (!attachment.isContentAvailable) {
            if (!downloadAttachment()) return Outcome.Failure(FileSaveError.WriteFailed)
            attachmentDisplayController.refreshAttachmentThumbnail(attachment)
        }

        val mimeType = attachment.mimeType ?: MimeTypeUtil.DEFAULT_ATTACHMENT_MIME_TYPE
        return fileSaver.save(
            location = location,
            fileName = fileName,
            mimeType = getSaveAttachmentMimeType(attachment.displayName, mimeType),
        ) { destinationUri ->
            writeAttachment(destinationUri.toAndroidUri())
        }
    }

    private suspend fun saveLocalAttachmentTo(documentUri: Uri) {
        val success = withContext(ioDispatcher) {
            try {
                writeAttachment(documentUri)
            } catch (e: IOException) {
                logger.error(tag = TAG, throwable = e) { "Error saving attachment" }
                false
            }
        }
        if (!success) displayAttachmentNotSavedMessage()
    }

    private suspend fun downloadAttachment(): Boolean = suspendCancellableCoroutine { continuation ->
        attachmentDisplayController.showAttachmentLoadingDialog()
        controller.loadAttachment(
            part = attachment.part,
            listener = object : SimpleMessagingListener() {
                override fun loadAttachmentFinished(accountId: AccountId, message: Message, part: Part) {
                    attachment.setContentAvailable()
                    attachmentDisplayController.hideAttachmentLoadingDialogOnMainThread()
                    if (continuation.isActive) {
                        continuation.resume(true)
                    }
                }

                override fun loadAttachmentFailed(
                    accountId: AccountId,
                    message: Message,
                    part: Part,
                    reason: String?,
                ) {
                    attachmentDisplayController.hideAttachmentLoadingDialogOnMainThread()
                    if (continuation.isActive) {
                        continuation.resume(false)
                    }
                }
            },
        )
    }

    private suspend fun viewLocalAttachment() {
        val intent = withContext(ioDispatcher) { getBestViewIntent() }
        if (intent != null) {
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                val errorMsg = context.getString(R.string.message_view_no_viewer, attachment.mimeType)
                displayMessageToUser(errorMsg)
            }
        }
    }

    /**
     * @return `false` if the attachment or the document couldn't be opened.
     */
    @Throws(IOException::class)
    private fun writeAttachment(documentUri: Uri): Boolean {
        val contentResolver = context.contentResolver
        return contentResolver.openInputStream(attachment.internalUri).use { inputStream ->
            contentResolver.openOutputStream(documentUri, "wt").use { outputStream ->
                if (inputStream != null && outputStream != null) {
                    IOUtils.copy(inputStream, outputStream)
                    outputStream.flush()
                    true
                } else {
                    false
                }
            }
        }
    }

    @WorkerThread
    private fun getBestViewIntent(): Intent? {
        return try {
            val intentDataUri = AttachmentTempFileProvider.createTempUriForContentUri(
                context,
                attachment.internalUri,
                attachment.displayName,
            )
            if (messageFileLauncher.isMessageFile(attachment.displayName, attachment.mimeType)) {
                messageFileLauncher.createIntent(intentDataUri)
            } else {
                attachment.mimeType
                    ?.let { viewIntentFinder.getBestViewIntent(intentDataUri, attachment.displayName, it) }
            }
        } catch (e: IOException) {
            logger.error(tag = TAG, throwable = e) { "Error creating temp file for attachment!" }
            return null
        }
    }

    private fun displayAttachmentNotSavedMessage() {
        val message = context.getString(R.string.message_view_status_attachment_not_saved)
        displayMessageToUser(message)
    }

    private fun displayMessageToUser(message: String?) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
