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
import kotlinx.serialization.Serializable
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.file.SaveLocation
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
 * @property incompleteCount The number of saved files with missing parts.
 * @property savedFileName The name of the file if only one was saved.
 */
@Serializable
internal data class EmlExportResult(
    val savedCount: Int = 0,
    val failedCount: Int = 0,
    val incompleteCount: Int = 0,
    val savedFileName: String? = null,
) {
    val processedCount: Int
        get() = savedCount + failedCount

    operator fun plus(other: EmlExportResult): EmlExportResult {
        val savedCount = savedCount + other.savedCount
        return EmlExportResult(
            savedCount = savedCount,
            failedCount = failedCount + other.failedCount,
            incompleteCount = incompleteCount + other.incompleteCount,
            savedFileName = if (savedCount == 1) savedFileName ?: other.savedFileName else null,
        )
    }
}

/**
 * Saves emails as `.eml` files.
 */
@Suppress("LongParameterList", "TooManyFunctions")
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
        return getMessage(reference)?.let(::getFileName)
    }

    /**
     * @return All emails of the conversations that [references] belong to, each of them once. Emails that no longer
     *   exist are included, so they can be reported.
     */
    suspend fun findThreadMessages(references: List<MessageReference>): List<MessageReference> {
        return references.flatMap { reference ->
            messageSource.getMessages(reference, isThread = true).map { it.reference }.ifEmpty { listOf(reference) }
        }.distinct()
    }

    /**
     * Downloads missing parts, if that's possible. Use this before the export.
     *
     * @param onDownload Called if there is something to download.
     */
    suspend fun download(references: List<MessageReference>, onDownload: () -> Unit) {
        val incompleteReferences = references.filter { getMessage(it)?.isIncomplete == true }
        if (incompleteReferences.isEmpty()) return

        onDownload()
        incompleteReferences.groupBy { it.accountId }.forEach { (accountId, accountReferences) ->
            download(accountId, accountReferences)
        }
    }

    /**
     * Creates a file for an email.
     */
    suspend fun export(reference: MessageReference, location: SaveLocation): EmlExportResult {
        val message = getMessage(reference) ?: return EmlExportResult(failedCount = 1)
        val outcome = fileSaver.save(location, getFileName(message), EML_MIME_TYPE) { destinationUri ->
            messageExporter.export(message.contentUri, destinationUri).isSuccess
        }
        return when (outcome) {
            is Outcome.Success -> createSavedResult(message, outcome.data.name)
            is Outcome.Failure -> EmlExportResult(failedCount = 1)
        }
    }

    /**
     * Writes an email to a file the user has created.
     */
    suspend fun exportTo(destinationUri: Uri, reference: MessageReference): EmlExportResult {
        val message = getMessage(reference)
        return if (message != null && write(message, destinationUri)) {
            createSavedResult(message, fileName = null)
        } else {
            EmlExportResult(failedCount = 1)
        }
    }

    private fun createSavedResult(message: EmlMessage, fileName: String?) = EmlExportResult(
        savedCount = 1,
        incompleteCount = if (message.isIncomplete) 1 else 0,
        savedFileName = fileName,
    )

    private suspend fun getMessage(reference: MessageReference): EmlMessage? {
        return messageSource.getMessages(reference, isThread = false).firstOrNull()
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
