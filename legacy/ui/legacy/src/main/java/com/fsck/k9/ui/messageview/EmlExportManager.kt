package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference
import com.eygraber.uri.Uri
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.file.SaveLocation

private const val TAG = "EmlExportManager"

/** An email is skipped if the app was closed this often while exporting it, so the export always gets to the end. */
internal const val MAX_ATTEMPTS = 3

/**
 * The state of a running export.
 *
 * @property isDownloading Whether missing parts of the emails are downloaded.
 */
internal data class EmlExportState(
    val result: EmlExportResult,
    val totalCount: Int,
    val isDownloading: Boolean = false,
)

/**
 * Exports several emails in the background. If the app is closed, the export continues with the remaining emails.
 */
@Suppress("LongParameterList")
internal class EmlExportManager(
    private val exporter: EmlExporter,
    private val store: EmlExportStore,
    private val scheduler: EmlExportScheduler,
    private val folderAccess: FolderAccess,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * @param isThreads Whether to export all emails of the conversations that [references] belong to.
     */
    suspend fun start(
        references: List<MessageReference>,
        isThreads: Boolean,
        location: SaveLocation,
    ) = withContext(ioDispatcher) {
        val folderUri = when (location) {
            SaveLocation.Downloads -> null
            is SaveLocation.Folder -> location.uri.toString()
        }
        if (folderUri != null) folderAccess.keep(folderUri)

        val id = UUID.randomUUID().toString()
        store.save(id, EmlExport(references.distinct().map { it.toIdentityString() }, isThreads, folderUri))
        scheduler.schedule(id)
    }

    /**
     * Files that were already saved are kept.
     */
    suspend fun cancel(id: String) = withContext(ioDispatcher) {
        scheduler.cancel(id)
        finish(id)
    }

    /**
     * Exports the emails that weren't exported yet.
     *
     * @return `null` if the export was canceled.
     */
    suspend fun run(id: String, onStateChanged: (EmlExportState) -> Unit): FinishedExport? = withContext(ioDispatcher) {
        val export = store.load(id)?.let { findMessages(id, it) } ?: return@withContext null
        val location = export.folderUri?.let { SaveLocation.Folder(Uri.parse(it)) } ?: SaveLocation.Downloads
        var progress = store.loadProgress(id)
        var state = EmlExportState(progress.result, export.references.size)
        onStateChanged(state)

        val references = export.references.drop(progress.result.processedCount).map(MessageReference::parse)
        exporter.download(references.filterNotNull()) { onStateChanged(state.copy(isDownloading = true)) }

        progress = progress.copy(attemptCount = progress.attemptCount + 1)
        store.saveProgress(id, progress)
        for (reference in references) {
            ensureActive()
            // The progress is always saved together with the file. Otherwise the email would be exported again.
            withContext(NonCancellable) {
                val isSkipped = reference == null || progress.attemptCount > MAX_ATTEMPTS
                val result = if (isSkipped) EmlExportResult(failedCount = 1) else export(reference, location)
                progress = EmlExportProgress(progress.result + result, attemptCount = 1)
                store.saveProgress(id, progress)
            }
            state = state.copy(result = progress.result)
            onStateChanged(state)
        }

        finish(id)
        FinishedExport(progress.result, location)
    }

    /**
     * Only looks up the emails of conversations once. Otherwise the progress would be wrong after new emails arrive.
     */
    private suspend fun findMessages(id: String, export: EmlExport): EmlExport {
        if (!export.isThreads) return export

        val references = exporter.findThreadMessages(export.references.mapNotNull(MessageReference::parse))
        return export.copy(references = references.map { it.toIdentityString() }, isThreads = false)
            .also { if (store.load(id) != null) store.save(id, it) }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun export(reference: MessageReference, location: SaveLocation): EmlExportResult = try {
        exporter.export(reference, location)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // For example because the account was removed.
        logger.warn(TAG) { "Failed to export an email: ${e::class.simpleName}" }
        EmlExportResult(failedCount = 1)
    }

    private fun finish(id: String) {
        val folderUri = store.load(id)?.folderUri
        store.delete(id)
        if (folderUri != null && !store.isFolderInUse(folderUri)) folderAccess.release(folderUri)
    }

    data class FinishedExport(val result: EmlExportResult, val location: SaveLocation)
}
