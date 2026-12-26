package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference
import com.eygraber.uri.Uri
import java.io.IOException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompletionSource
import net.thunderbird.feature.mail.download.MessageCompletionSource.CompletionListener
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder
import net.thunderbird.feature.mail.message.export.MessageExporter
import net.thunderbird.feature.mail.message.export.MessageFileNameSuggester

private const val TAG = "EmlExporter"
private const val FILE_EXTENSION = "eml"
internal const val EML_MIME_TYPE = "message/rfc822"

/** Space that is left for other apps, and for the exported files. */
internal const val MIN_FREE_SPACE = 500L * 1024 * 1024

/**
 * @property savedFile The file if only one was saved.
 * @property incompleteCount The number of saved files with missing parts.
 */
internal data class EmlExportResult(
    val files: SaveAllResult,
    val savedFile: SavedFile? = null,
    val incompleteCount: Int = 0,
)

/**
 * Saves emails as `.eml` files. Missing parts of the emails are downloaded first, if that's possible.
 */
@Suppress("LongParameterList")
internal class EmlExporter(
    private val messageSource: EmlMessageSource,
    private val messageCompletionSource: MessageCompletionSource,
    private val messageExporter: MessageExporter,
    private val fileNameSuggester: MessageFileNameSuggester,
    private val fileSaver: FileSaver,
    private val clock: Clock,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun isAvailable(location: SaveLocation): Boolean = when (location) {
        SaveLocation.Downloads -> fileSaver.isDownloadsSupported
        is SaveLocation.Folder -> fileSaver.getFolderName(location) != null
    }

    /**
     * @return `null` if the email no longer exists.
     */
    suspend fun suggestFileName(reference: MessageReference): String? {
        return messageSource.getMessages(reference, isThread = false).firstOrNull()?.let(::getFileName)
    }

    /**
     * Saves each email in its own file.
     *
     * @param isThreads Whether to export all emails of the conversations that [references] belong to.
     * @param onDownload Called before missing parts are downloaded.
     */
    suspend fun export(
        references: List<MessageReference>,
        isThreads: Boolean,
        location: SaveLocation,
        onDownload: () -> Unit,
    ): EmlExportResult {
        val messagesByReference = references.distinct().map { messageSource.getMessages(it, isThreads) }
        val missingCount = messagesByReference.count { it.isEmpty() }
        val messages = complete(messagesByReference.flatten().distinctBy { it.reference }, onDownload)

        var savedFile: SavedFile? = null
        var incompleteCount = 0
        val result = saveAll(messages) { message ->
            val outcome = save(message, location)
            if (outcome is Outcome.Success) {
                savedFile = outcome.data
                if (message.isIncomplete) incompleteCount++
            }
            outcome
        }
        val failedCount = missingCount + if (result.isFolderUnavailable) messages.size else result.failedCount
        return EmlExportResult(
            files = SaveAllResult(result.savedCount, failedCount),
            savedFile = savedFile.takeIf { result.savedCount == 1 },
            incompleteCount = incompleteCount,
        )
    }

    /**
     * Writes an email to a file the user has created.
     *
     * @param onDownload Called before missing parts are downloaded.
     */
    suspend fun exportTo(destinationUri: Uri, reference: MessageReference, onDownload: () -> Unit): EmlExportResult {
        val message = complete(messageSource.getMessages(reference, isThread = false), onDownload).firstOrNull()
        val isSaved = message != null && write(message, destinationUri)
        return EmlExportResult(
            files = if (isSaved) SaveAllResult(savedCount = 1) else SaveAllResult(failedCount = 1),
            incompleteCount = if (isSaved && message.isIncomplete) 1 else 0,
        )
    }

    private suspend fun save(message: EmlMessage, location: SaveLocation): Outcome<SavedFile, FileSaveError> {
        return fileSaver.save(location, getFileName(message), EML_MIME_TYPE) { destinationUri ->
            messageExporter.export(message.contentUri, destinationUri).isSuccess
        }
    }

    private suspend fun write(message: EmlMessage, destinationUri: Uri): Boolean = withContext(ioDispatcher) {
        try {
            messageExporter.export(message.contentUri, destinationUri).isSuccess
        } catch (e: IOException) {
            logger.warn(TAG) { "Failed to export an email: ${e::class.simpleName}" }
            false
        } catch (e: SecurityException) {
            logger.warn(TAG) { "Failed to export an email: ${e::class.simpleName}" }
            false
        }
    }

    private fun getFileName(message: EmlMessage): String {
        val dateTime = message.date?.toLocalDateTime(TimeZone.UTC)
            ?: clock.now().toLocalDateTime(TimeZone.currentSystemDefault())
        return fileNameSuggester.suggestFileName(message.subject, dateTime, FILE_EXTENSION)
    }

    /**
     * @return All [messages] with their current state. Those that couldn't be downloaded are still incomplete.
     */
    private suspend fun complete(messages: List<EmlMessage>, onDownload: () -> Unit): List<EmlMessage> {
        val incompleteMessages = messages.filter { it.isIncomplete }
        if (incompleteMessages.isEmpty()) return messages

        onDownload()
        incompleteMessages.map { it.reference }
            .groupBy { it.accountId }
            .forEach { (accountId, references) -> download(accountId, references) }

        return messages.map { message ->
            if (message.isIncomplete) {
                messageSource.getMessages(message.reference, isThread = false).firstOrNull() ?: message
            } else {
                message
            }
        }
    }

    private suspend fun download(accountId: AccountId, references: List<MessageReference>) {
        val listener = object : CompletionListener {
            override fun onBeforeMessage(messageServerId: String): Boolean {
                return messageCompletionSource.getFreeSpace() >= MIN_FREE_SPACE
            }

            override fun onMessageFailed(messageServerId: String) = Unit
        }
        for ((folderId, folderReferences) in references.groupBy { it.folderId }) {
            val messages = MessagesInFolder(folderId, folderReferences.map { it.uid })
            try {
                messageCompletionSource.completeMessages(accountId, messages, listener)
            } catch (e: MailDownloadException.FolderFailed) {
                logger.warn(TAG, e) { "Failed to download the emails of a folder" }
            } catch (e: MailDownloadException) {
                logger.warn(TAG, e) { "Failed to connect to the server" }
                return
            } catch (e: UnsupportedOperationException) {
                // Only the case for accounts used in development.
                logger.warn(TAG, e) { "The emails of this account can't be downloaded" }
                return
            }
        }
    }
}
