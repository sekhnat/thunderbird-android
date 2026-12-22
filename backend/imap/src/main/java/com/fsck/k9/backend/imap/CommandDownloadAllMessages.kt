package com.fsck.k9.backend.imap

import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.backend.api.BackendFolder.MoreMessages
import com.fsck.k9.backend.api.BackendStorage
import com.fsck.k9.backend.api.MessageDownloadListener
import com.fsck.k9.backend.api.ServerFolderSummary
import com.fsck.k9.mail.FetchProfile
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.store.imap.FetchListener
import com.fsck.k9.mail.store.imap.ImapFolder
import com.fsck.k9.mail.store.imap.ImapMessage
import com.fsck.k9.mail.store.imap.ImapStore
import com.fsck.k9.mail.store.imap.OpenMode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.Flag

private const val TAG = "CommandDownloadAllMessages"

private const val BATCH_SIZE = 20
private const val MAX_SIZE_SAMPLES = 1000

/**
 * Downloads all messages of a folder including their attachments, starting with the newest one.
 *
 * Messages that are already present are skipped, so the download can be stopped and continued at any time.
 */
internal class CommandDownloadAllMessages(
    private val backendStorage: BackendStorage,
    private val imapStore: ImapStore,
    private val logger: Logger,
) {
    suspend fun getFolderSummary(folderServerId: String): ServerFolderSummary {
        return useFolder(folderServerId) { remoteFolder ->
            val messages = remoteFolder.getAllMessages()
            val samples = messages.takeEvenly(MAX_SIZE_SAMPLES)
            remoteFolder.fetch(samples, fetchProfileOf(FetchProfile.Item.SIZE), listener = null, maxDownloadSize = 0)
            val averageSize = if (samples.isEmpty()) 0.0 else samples.map { it.size }.average()

            ServerFolderSummary(messageCount = messages.size, estimatedSize = (averageSize * messages.size).toLong())
        }
    }

    suspend fun downloadAllMessages(folderServerId: String, listener: MessageDownloadListener) {
        val backendFolder = backendStorage.getFolder(folderServerId)
        // From now on, a regular sync must not remove messages because they are older than the ones it looks at.
        backendFolder.setFolderExtraNumber(EXTRA_KEEP_OLD_MESSAGES, 1)

        useFolder(folderServerId) { remoteFolder ->
            backendFolder.updateUidValidity(remoteFolder, logger)

            // New messages are left to the regular sync, so there is a notification for them.
            val highestKnownUid = backendFolder.getFolderExtraNumber(EXTRA_HIGHEST_KNOWN_UID) ?: 0
            val messages = remoteFolder.getAllMessages()
                .filter { highestKnownUid == 0L || it.uid.toLong() <= highestKnownUid }
                .sortedByDescending { it.uid.toLong() }
            val presentMessageServerIds = backendFolder.getMessageServerIds()
            val missingMessageServerIds = messages.map { it.uid }
                .filter { backendFolder.isDownloadNeeded(it, isListed = it in presentMessageServerIds) }
            listener.onStarted(
                totalCount = messages.size,
                presentCount = messages.size - missingMessageServerIds.size,
            )

            missingMessageServerIds.chunked(BATCH_SIZE).forEach { batch ->
                currentCoroutineContext().ensureActive()
                listener.onBeforeBatch()
                downloadBatch(remoteFolder, backendFolder, batch, listener)
            }
        }
        backendFolder.setMoreMessages(MoreMessages.FALSE)
    }

    private suspend fun downloadBatch(
        remoteFolder: ImapFolder,
        backendFolder: BackendFolder,
        messageServerIds: List<String>,
        listener: MessageDownloadListener,
    ) {
        // Creates new objects for each batch, because they hold on to the downloaded content.
        val messages = messageServerIds.map { remoteFolder.getMessage(it) }
        remoteFolder.fetch(
            messages = messages,
            fetchProfile = fetchProfileOf(FetchProfile.Item.FLAGS, FetchProfile.Item.ENVELOPE),
            listener = null,
            maxDownloadSize = 0,
        )

        val savedMessageServerIds = mutableSetOf<String>()
        val saveMessage = object : FetchListener {
            override suspend fun onFetchResponse(message: ImapMessage, isFirstResponse: Boolean) {
                if (message.isSet(Flag.DELETED) || saveMessage(backendFolder, message)) {
                    savedMessageServerIds += message.uid
                }
            }
        }
        remoteFolder.fetch(
            messages = messages,
            fetchProfile = fetchProfileOf(FetchProfile.Item.BODY),
            listener = saveMessage,
            maxDownloadSize = 0,
        )
        messageServerIds.forEach { listener.onMessageProcessed(isSuccessful = it in savedMessageServerIds) }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun saveMessage(backendFolder: BackendFolder, message: ImapMessage): Boolean {
        return try {
            backendFolder.saveMessage(message, MessageDownloadState.FULL)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // One broken message must not prevent downloading the others.
            logger.error(TAG, e) { "Failed to save a message" }
            false
        } finally {
            deleteTemporaryFiles(message)
        }
    }

    /**
     * The content of a message is written to temporary files that are only deleted when it is read. Because that isn't
     * the case for all parts of a saved message, thousands of files would be left.
     */
    private fun deleteTemporaryFiles(part: Part) {
        when (val body = part.body) {
            is BinaryTempFileBody -> body.file?.delete()
            is Multipart -> body.bodyParts.forEach { deleteTemporaryFiles(it) }
            is Part -> deleteTemporaryFiles(body)
        }
    }

    private suspend fun <T> useFolder(folderServerId: String, block: suspend (ImapFolder) -> T): T {
        val remoteFolder = imapStore.getFolder(folderServerId)
        return try {
            remoteFolder.open(OpenMode.READ_ONLY)
            block(remoteFolder)
        } finally {
            remoteFolder.close()
        }
    }

    private fun ImapFolder.getAllMessages(): List<ImapMessage> {
        val messageCount = messageCount
        return if (messageCount > 0) {
            getMessages(start = 1, end = messageCount, earliestDate = null, listener = null)
        } else {
            emptyList()
        }
    }

    /**
     * Messages the user deleted are still present as placeholder, but not listed. They must not be downloaded again.
     */
    private fun BackendFolder.isDownloadNeeded(messageServerId: String, isListed: Boolean): Boolean {
        return if (isListed) {
            val flags = getMessageFlags(messageServerId)
            Flag.DELETED !in flags && Flag.X_DOWNLOADED_FULL !in flags
        } else {
            !isMessagePresent(messageServerId)
        }
    }

    private fun fetchProfileOf(vararg items: FetchProfile.Item) = FetchProfile().apply { addAll(items) }
}

internal fun <T> List<T>.takeEvenly(maxCount: Int): List<T> {
    return if (size <= maxCount) this else List(maxCount) { this[(it.toLong() * size / maxCount).toInt()] }
}
