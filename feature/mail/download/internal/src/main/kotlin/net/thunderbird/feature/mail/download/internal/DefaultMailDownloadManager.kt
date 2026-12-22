package net.thunderbird.feature.mail.download.internal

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
import net.thunderbird.feature.mail.download.FolderDownloadListener
import net.thunderbird.feature.mail.download.MailDownload
import net.thunderbird.feature.mail.download.MailDownload.Status
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MailDownloadManager
import net.thunderbird.feature.mail.download.MailDownloadScheduler
import net.thunderbird.feature.mail.download.MailDownloadSource
import net.thunderbird.feature.mail.download.MailDownloadStore
import net.thunderbird.feature.mail.folder.FolderId

private const val TAG = "MailDownloadManager"

/** Space that is left for other apps, and for the messages that are being downloaded. */
internal const val MIN_FREE_SPACE = 500L * 1024 * 1024

@Suppress("TooManyFunctions")
internal class DefaultMailDownloadManager(
    private val source: MailDownloadSource,
    private val store: MailDownloadStore,
    private val scheduler: MailDownloadScheduler,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MailDownloadManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val downloads = ConcurrentHashMap<AccountId, MutableStateFlow<MailDownload?>>()

    override fun observe(accountId: AccountId): Flow<MailDownload?> {
        return flow { emitAll(getDownload(accountId)) }.flowOn(ioDispatcher)
    }

    override suspend fun start(
        accountId: AccountId,
        folders: List<MailDownload.Folder>,
        isMeteredNetworkAllowed: Boolean,
    ) = withContext(ioDispatcher) {
        getDownload(accountId).value = MailDownload(folders, isMeteredNetworkAllowed)
        save(accountId)
        scheduler.schedule(accountId, isMeteredNetworkAllowed)
    }

    override suspend fun pause(accountId: AccountId) = withContext(ioDispatcher) {
        update(accountId) { if (it.status.isActive) it.copy(status = Status.PAUSED) else it }
        save(accountId)
        scheduler.cancel(accountId)
    }

    override suspend fun resume(accountId: AccountId) = withContext(ioDispatcher) {
        val download = update(accountId) { it.copy(status = Status.WAITING) }
        if (download != null) {
            save(accountId)
            scheduler.schedule(accountId, download.isMeteredNetworkAllowed)
        }
    }

    override suspend fun cancel(accountId: AccountId) = withContext(ioDispatcher) {
        getDownload(accountId).value = null
        save(accountId)
        scheduler.cancel(accountId)
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun run(accountId: AccountId): Boolean = withContext(ioDispatcher) {
        if (getDownload(accountId).value?.status?.isActive != true) return@withContext true

        update(accountId) { it.copy(status = Status.RUNNING) }
        try {
            downloadFolders(accountId)
            stop(accountId, Status.FINISHED)
            true
        } catch (e: CancellationException) {
            // Only has an effect if the system stopped the job. Otherwise the user paused or canceled the download.
            stop(accountId, Status.WAITING)
            throw e
        } catch (e: MailDownloadException.ConnectionFailed) {
            logger.warn(TAG, e) { "Lost the connection. Trying again later." }
            stop(accountId, Status.WAITING)
            false
        } catch (e: MailDownloadException.LoginFailed) {
            logger.warn(TAG, e) { "Login failed" }
            stop(accountId, Status.LOGIN_FAILED)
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

    private suspend fun downloadFolders(accountId: AccountId) {
        val folders = getDownload(accountId).value?.folders.orEmpty()
        folders.filterNot { it.isDone }.forEach { folder ->
            update(accountId) { it.copy(currentFolderId = folder.id) }
            try {
                source.downloadFolder(accountId, folder.id, createListener(accountId, folder.id))
                updateFolder(accountId, folder.id) { it.copy(isDone = true, processedCount = it.totalCount) }
            } catch (e: MailDownloadException.FolderFailed) {
                logger.warn(TAG, e) { "Skipping a folder" }
                updateFolder(accountId, folder.id) { it.copy(isDone = true, isSkipped = true) }
            }
            save(accountId)
        }
    }

    private fun createListener(accountId: AccountId, folderId: FolderId) = object : FolderDownloadListener {
        override fun onStarted(totalCount: Int, presentCount: Int) = updateFolder(accountId, folderId) {
            it.copy(totalCount = totalCount, processedCount = presentCount, failedCount = 0)
        }

        override fun onBeforeBatch() {
            if (source.getFreeSpace() < MIN_FREE_SPACE) throw StorageFullException()
        }

        override fun onMessageProcessed(isSuccessful: Boolean) = updateFolder(accountId, folderId) {
            it.copy(
                processedCount = it.processedCount + 1,
                failedCount = if (isSuccessful) it.failedCount else it.failedCount + 1,
            )
        }
    }

    private fun stop(accountId: AccountId, status: Status) {
        update(accountId) { download ->
            if (download.status == Status.RUNNING) {
                download.copy(status = status, currentFolderId = null)
            } else {
                download
            }
        }
        save(accountId)
    }

    private fun updateFolder(
        accountId: AccountId,
        id: FolderId,
        transform: (MailDownload.Folder) -> MailDownload.Folder,
    ) {
        update(accountId) { download ->
            download.copy(folders = download.folders.map { if (it.id == id) transform(it) else it })
        }
    }

    private fun update(accountId: AccountId, transform: (MailDownload) -> MailDownload): MailDownload? {
        return getDownload(accountId).updateAndGet { download -> download?.let(transform) }
    }

    private fun getDownload(accountId: AccountId): MutableStateFlow<MailDownload?> {
        return downloads.computeIfAbsent(accountId) { MutableStateFlow(load(accountId)) }
    }

    private fun load(accountId: AccountId): MailDownload? {
        return try {
            val download = store.load(accountId)?.let { json.decodeFromString<MailDownload>(it) }
            // The app was closed while downloading. The system starts the job again when possible.
            if (download?.status == Status.RUNNING) download.copy(status = Status.WAITING) else download
        } catch (e: SerializationException) {
            logger.error(TAG, e) { "Failed to read the state of the download" }
            null
        }
    }

    private fun save(accountId: AccountId) {
        store.save(accountId, getDownload(accountId).value?.let { json.encodeToString(it) })
    }

    private class StorageFullException : Exception()
}
