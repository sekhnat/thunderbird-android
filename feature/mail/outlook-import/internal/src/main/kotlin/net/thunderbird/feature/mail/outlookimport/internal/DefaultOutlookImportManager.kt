package net.thunderbird.feature.mail.outlookimport.internal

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
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImport.Status
import net.thunderbird.feature.mail.outlookimport.OutlookImportException
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener.Result
import net.thunderbird.feature.mail.outlookimport.OutlookImportManager
import net.thunderbird.feature.mail.outlookimport.OutlookImportScheduler
import net.thunderbird.feature.mail.outlookimport.OutlookImportSource
import net.thunderbird.feature.mail.outlookimport.OutlookImportStore

private const val TAG = "OutlookImportManager"

/** Space that is left for other apps, and for the message that is being imported. */
internal const val MIN_FREE_SPACE = 500L * 1024 * 1024

@Suppress("TooManyFunctions")
internal class DefaultOutlookImportManager(
    private val source: OutlookImportSource,
    private val store: OutlookImportStore,
    private val scheduler: OutlookImportScheduler,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OutlookImportManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val imports = ConcurrentHashMap<AccountId, MutableStateFlow<OutlookImport?>>()

    override fun observe(accountId: AccountId): Flow<OutlookImport?> {
        return flow { emitAll(getImport(accountId)) }.flowOn(ioDispatcher)
    }

    override suspend fun start(accountId: AccountId, outlookImport: OutlookImport) = withContext(ioDispatcher) {
        getImport(accountId).value = outlookImport
        save(accountId)
        scheduler.schedule(accountId)
    }

    override suspend fun pause(accountId: AccountId) = withContext(ioDispatcher) {
        update(accountId) { if (it.status.isActive) it.copy(status = Status.PAUSED) else it }
        save(accountId)
        scheduler.cancel(accountId)
    }

    override suspend fun resume(accountId: AccountId) = withContext(ioDispatcher) {
        if (update(accountId) { it.copy(status = Status.WAITING) } != null) {
            save(accountId)
            scheduler.schedule(accountId)
        }
    }

    override suspend fun cancel(accountId: AccountId) = withContext(ioDispatcher) {
        val fileUri = getImport(accountId).value?.fileUri
        getImport(accountId).value = null
        save(accountId)
        scheduler.cancel(accountId)
        if (fileUri != null) source.releaseFile(fileUri)
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun run(accountId: AccountId): Boolean = withContext(ioDispatcher) {
        val outlookImport = getImport(accountId).value
        if (outlookImport?.status?.isActive != true) return@withContext true

        update(accountId) { it.copy(status = Status.RUNNING) }
        try {
            source.importMessages(accountId, outlookImport, createListener(accountId))
            stop(accountId, Status.FINISHED)
            true
        } catch (e: CancellationException) {
            // Only has an effect if the system stopped the job. Otherwise the user paused or canceled the import.
            stop(accountId, Status.WAITING)
            throw e
        } catch (e: OutlookImportException) {
            logger.warn(TAG, e) { "Failed to read the file" }
            stop(accountId, Status.FILE_UNAVAILABLE)
            true
        } catch (e: StorageFullException) {
            logger.warn(TAG, e) { "Not enough storage space" }
            stop(accountId, Status.STORAGE_FULL)
            true
        } catch (e: Exception) {
            logger.error(TAG, e) { "Unexpected error. Trying again later." }
            stop(accountId, Status.WAITING)
            false
        }
    }

    private fun createListener(accountId: AccountId) = object : OutlookImportListener {
        override fun onFolderStarted(folderId: Int, totalCount: Int) {
            update(accountId) { it.copy(currentFolderId = folderId) }
            updateFolder(accountId, folderId) {
                it.copy(totalCount = totalCount, processedCount = 0, skippedCount = 0, failedCount = 0)
            }
        }

        override fun onBeforeMessage() {
            if (source.getFreeSpace() < MIN_FREE_SPACE) throw StorageFullException()
        }

        override fun onMessageProcessed(folderId: Int, result: Result) = updateFolder(accountId, folderId) {
            it.copy(
                processedCount = it.processedCount + 1,
                skippedCount = if (result == Result.SKIPPED) it.skippedCount + 1 else it.skippedCount,
                failedCount = if (result == Result.FAILED) it.failedCount + 1 else it.failedCount,
            )
        }

        override fun onFolderFinished(folderId: Int) {
            updateFolder(accountId, folderId) { it.copy(isDone = true) }
            save(accountId)
        }
    }

    private fun stop(accountId: AccountId, status: Status) {
        update(accountId) { outlookImport ->
            if (outlookImport.status == Status.RUNNING) {
                outlookImport.copy(status = status, currentFolderId = null)
            } else {
                outlookImport
            }
        }
        save(accountId)
    }

    private fun updateFolder(
        accountId: AccountId,
        id: Int,
        transform: (OutlookImport.Folder) -> OutlookImport.Folder,
    ) {
        update(accountId) { outlookImport ->
            outlookImport.copy(folders = outlookImport.folders.map { if (it.id == id) transform(it) else it })
        }
    }

    private fun update(accountId: AccountId, transform: (OutlookImport) -> OutlookImport): OutlookImport? {
        return getImport(accountId).updateAndGet { it?.let(transform) }
    }

    private fun getImport(accountId: AccountId): MutableStateFlow<OutlookImport?> {
        return imports.computeIfAbsent(accountId) { MutableStateFlow(load(accountId)) }
    }

    private fun load(accountId: AccountId): OutlookImport? {
        return try {
            val outlookImport = store.load(accountId)?.let { json.decodeFromString<OutlookImport>(it) }
            // The app was closed while importing. The system starts the job again when possible.
            if (outlookImport?.status == Status.RUNNING) {
                outlookImport.copy(status = Status.WAITING)
            } else {
                outlookImport
            }
        } catch (e: SerializationException) {
            logger.error(TAG, e) { "Failed to read the state of the import" }
            null
        }
    }

    private fun save(accountId: AccountId) {
        store.save(accountId, getImport(accountId).value?.let { json.encodeToString(it) })
    }

    private class StorageFullException : Exception()
}
