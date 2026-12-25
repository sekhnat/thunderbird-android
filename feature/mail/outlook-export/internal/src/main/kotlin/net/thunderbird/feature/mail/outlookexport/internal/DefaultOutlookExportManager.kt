package net.thunderbird.feature.mail.outlookexport.internal

import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExport.Status
import net.thunderbird.feature.mail.outlookexport.OutlookExportException
import net.thunderbird.feature.mail.outlookexport.OutlookExportManager
import net.thunderbird.feature.mail.outlookexport.OutlookExportScheduler
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.Result
import net.thunderbird.feature.mail.outlookexport.OutlookExportStore

private const val TAG = "OutlookExportManager"

/** The export starts from the beginning each time, so this prevents running forever without getting to the end. */
internal const val MAX_ATTEMPTS = 3

@Suppress("TooManyFunctions")
internal class DefaultOutlookExportManager(
    private val source: OutlookExportSource,
    private val store: OutlookExportStore,
    private val scheduler: OutlookExportScheduler,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OutlookExportManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val exports = ConcurrentHashMap<AccountId, MutableStateFlow<OutlookExport?>>()

    override fun observe(accountId: AccountId): Flow<OutlookExport?> {
        return flow { emitAll(getExport(accountId)) }.flowOn(ioDispatcher)
    }

    override suspend fun start(accountId: AccountId, outlookExport: OutlookExport) = withContext(ioDispatcher) {
        source.keepAccess(outlookExport.fileUri)
        getExport(accountId).value = outlookExport
        save(accountId)
        scheduler.schedule(accountId)
    }

    override suspend fun cancel(accountId: AccountId) = withContext(ioDispatcher) {
        val outlookExport = getExport(accountId).value
        getExport(accountId).value = null
        save(accountId)
        scheduler.cancel(accountId)
        if (outlookExport?.status?.isActive == true) source.deleteFile(outlookExport.fileUri)
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun run(accountId: AccountId): Boolean = withContext(ioDispatcher) {
        val outlookExport = update(accountId) { it.copy(attemptCount = it.attemptCount + 1) }
        if (outlookExport?.status?.isActive != true) return@withContext true
        if (outlookExport.attemptCount > MAX_ATTEMPTS) {
            stop(accountId, Status.INTERRUPTED)
            return@withContext true
        }

        save(accountId)
        try {
            if (outlookExport.isCompletingMessages) completeMessages(accountId, outlookExport)
            exportMessages(accountId, outlookExport)
            stop(accountId, Status.FINISHED)
            true
        } catch (e: CancellationException) {
            // Only has an effect if the system stopped the job. Otherwise the user canceled the export.
            stop(accountId, Status.WAITING)
            throw e
        } catch (e: OutlookExportException) {
            logger.warn(TAG, e) { "Failed to write the file" }
            stop(
                accountId,
                when (e) {
                    is OutlookExportException.StorageFull -> Status.STORAGE_FULL
                    is OutlookExportException.FileUnavailable -> Status.FILE_UNAVAILABLE
                },
            )
            true
        } catch (e: Exception) {
            logger.error(TAG, e) { "Unexpected error. Trying again later." }
            stop(accountId, Status.WAITING)
            false
        }
    }

    /** Messages that can't be completed are still exported. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun completeMessages(accountId: AccountId, outlookExport: OutlookExport) {
        begin(accountId, Status.DOWNLOADING)
        try {
            source.completeMessages(accountId, outlookExport.folderIds, createCompletionListener(accountId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn(TAG, e) { "Failed to download missing parts" }
        }
    }

    private suspend fun exportMessages(accountId: AccountId, outlookExport: OutlookExport) {
        begin(accountId, Status.RUNNING)
        source.exportMessages(accountId, outlookExport, createExportListener(accountId))
    }

    private fun begin(accountId: AccountId, status: Status) = update(accountId) {
        it.copy(
            status = status,
            totalCount = 0,
            processedCount = 0,
            incompleteCount = 0,
            failedCount = 0,
            currentFolder = null,
        )
    }

    private fun createCompletionListener(accountId: AccountId) = object : OutlookExportSource.CompletionListener {
        override fun onStarted(totalCount: Int) {
            update(accountId) { it.copy(totalCount = totalCount) }
        }

        override fun onMessageProcessed() {
            update(accountId) { it.copy(processedCount = it.processedCount + 1) }
        }
    }

    private fun createExportListener(accountId: AccountId) = object : OutlookExportSource.ExportListener {
        override fun onStarted(totalCount: Int) {
            update(accountId) { it.copy(totalCount = totalCount) }
        }

        override fun onFolderStarted(name: String) {
            update(accountId) { it.copy(currentFolder = name) }
        }

        override fun onMessageProcessed(result: Result) {
            update(accountId) {
                it.copy(
                    processedCount = it.processedCount + 1,
                    incompleteCount = if (result == Result.INCOMPLETE) it.incompleteCount + 1 else it.incompleteCount,
                    failedCount = if (result == Result.FAILED) it.failedCount + 1 else it.failedCount,
                )
            }
        }
    }

    /**
     * Unless the export will be started again, the file isn't needed anymore if it is incomplete.
     */
    private fun stop(accountId: AccountId, status: Status) {
        val outlookExport = update(accountId) { it.copy(status = status, currentFolder = null) } ?: return
        save(accountId)
        when {
            status == Status.FINISHED -> source.releaseFile(outlookExport.fileUri)
            !status.isActive -> source.deleteFile(outlookExport.fileUri)
        }
    }

    private fun update(accountId: AccountId, transform: (OutlookExport) -> OutlookExport): OutlookExport? {
        return getExport(accountId).updateAndGet { it?.let(transform) }
    }

    private fun getExport(accountId: AccountId): MutableStateFlow<OutlookExport?> {
        return exports.computeIfAbsent(accountId) { MutableStateFlow(load(accountId)) }
    }

    private fun load(accountId: AccountId): OutlookExport? {
        return try {
            val outlookExport = store.load(accountId)?.let { json.decodeFromString<OutlookExport>(it) }
            // The app was closed while exporting. The system starts the job again when possible.
            if (outlookExport?.status?.isActive == true) {
                outlookExport.copy(status = Status.WAITING)
            } else {
                outlookExport
            }
        } catch (e: SerializationException) {
            logger.error(TAG, e) { "Failed to read the state of the export" }
            null
        }
    }

    private fun save(accountId: AccountId) {
        store.save(accountId, getExport(accountId).value?.let { json.encodeToString(it) })
    }
}
