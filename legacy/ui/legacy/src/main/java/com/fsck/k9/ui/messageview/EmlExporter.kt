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
import net.thunderbird.feature.mail.message.export.MessageExporter
import net.thunderbird.feature.mail.message.export.MessageFileNameSuggester

private const val TAG = "EmlExporter"
private const val FILE_EXTENSION = "eml"
internal const val EML_MIME_TYPE = "message/rfc822"

/**
 * Saves emails as `.eml` files.
 */
@Suppress("LongParameterList")
internal class EmlExporter(
    private val messageSource: EmlMessageSource,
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
        return messageSource.getMessage(reference)?.let(::getFileName)
    }

    suspend fun export(reference: MessageReference, location: SaveLocation): Outcome<SavedFile, FileSaveError> {
        val message = messageSource.getMessage(reference) ?: return Outcome.Failure(FileSaveError.WriteFailed)
        return fileSaver.save(location, getFileName(message), EML_MIME_TYPE) { destinationUri ->
            messageExporter.export(message.contentUri, destinationUri).isSuccess
        }
    }

    /**
     * Writes an email to a file the user has created.
     *
     * @return Whether that was successful.
     */
    suspend fun exportTo(destinationUri: Uri, reference: MessageReference): Boolean = withContext(ioDispatcher) {
        val message = messageSource.getMessage(reference) ?: return@withContext false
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
}
