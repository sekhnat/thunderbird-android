package com.fsck.k9.backend.imap

import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.backend.api.BackendStorage
import com.fsck.k9.backend.api.MessageCompletionListener
import com.fsck.k9.mail.FetchProfile
import com.fsck.k9.mail.helper.fetchProfileOf
import com.fsck.k9.mail.internet.deleteTemporaryFiles
import com.fsck.k9.mail.store.imap.FetchListener
import com.fsck.k9.mail.store.imap.ImapFolder
import com.fsck.k9.mail.store.imap.ImapMessage
import com.fsck.k9.mail.store.imap.ImapStore
import com.fsck.k9.mail.store.imap.OpenMode
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import net.thunderbird.components.core.logging.Logger

private const val TAG = "CommandCompleteMessages"

/**
 * Downloads the missing content of messages one by one, so a large message doesn't undo the progress of others.
 */
internal class CommandCompleteMessages(
    private val backendStorage: BackendStorage,
    private val imapStore: ImapStore,
    private val logger: Logger,
) {
    suspend fun completeMessages(
        folderServerId: String,
        messageServerIds: List<String>,
        listener: MessageCompletionListener,
    ) {
        val backendFolder = backendStorage.getFolder(folderServerId)
        val remoteFolder = imapStore.getFolder(folderServerId)
        try {
            remoteFolder.open(OpenMode.READ_ONLY)
            // Otherwise the content of a different message could be added.
            backendFolder.updateUidValidity(remoteFolder, logger)

            for (messageServerId in messageServerIds) {
                currentCoroutineContext().ensureActive()
                if (!listener.onBeforeMessage(messageServerId)) break
                if (completeMessage(remoteFolder, backendFolder, messageServerId)) {
                    listener.onMessageCompleted(messageServerId)
                } else {
                    listener.onMessageFailed(messageServerId)
                }
            }
        } finally {
            remoteFolder.close()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun completeMessage(
        remoteFolder: ImapFolder,
        backendFolder: BackendFolder,
        messageServerId: String,
    ): Boolean {
        val message = remoteFolder.getMessage(messageServerId)
        var isFound = false
        return try {
            remoteFolder.fetch(
                messages = listOf(message),
                fetchProfile = fetchProfileOf(FetchProfile.Item.BODY),
                listener = object : FetchListener {
                    override suspend fun onFetchResponse(message: ImapMessage, isFirstResponse: Boolean) {
                        isFound = true
                    }
                },
                maxDownloadSize = 0,
            )
            if (isFound) backendFolder.completeMessage(message)
            isFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generateSequence<Throwable>(e) { it.cause }.any { it is IOException }) throw e
            logger.error(TAG, e) { "Failed to complete a message" }
            false
        } finally {
            message.deleteTemporaryFiles()
        }
    }
}
