package com.fsck.k9.backend.pop3

import com.fsck.k9.backend.api.BackendFolder
import com.fsck.k9.backend.api.BackendStorage
import com.fsck.k9.backend.api.MessageCompletionListener
import com.fsck.k9.mail.FetchProfile
import com.fsck.k9.mail.FetchProfile.Item.BODY
import com.fsck.k9.mail.helper.fetchProfileOf
import com.fsck.k9.mail.internet.deleteTemporaryFiles
import com.fsck.k9.mail.store.pop3.Pop3ErrorResponse
import com.fsck.k9.mail.store.pop3.Pop3Folder
import com.fsck.k9.mail.store.pop3.Pop3Store
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import net.thunderbird.components.core.logging.Logger

private const val TAG = "CommandCompleteMessages"

/**
 * Downloads the missing content of messages one by one.
 */
internal class CommandCompleteMessages(
    private val backendStorage: BackendStorage,
    private val pop3Store: Pop3Store,
    private val logger: Logger,
) {
    suspend fun completeMessages(
        folderServerId: String,
        messageServerIds: List<String>,
        listener: MessageCompletionListener,
    ) {
        val backendFolder = backendStorage.getFolder(folderServerId)
        val remoteFolder = pop3Store.getFolder(folderServerId)
        try {
            remoteFolder.open()
            // Looks up the numbers of all messages at once. Otherwise the server would list them for each message.
            remoteFolder.fetch(messageServerIds.map { remoteFolder.getMessage(it) }, FetchProfile(), null, 0)

            for (messageServerId in messageServerIds) {
                currentCoroutineContext().ensureActive()
                val canContinue = listener.onBeforeMessage(messageServerId) &&
                    completeMessage(remoteFolder, backendFolder, messageServerId, listener)
                if (!canContinue) break
            }
        } finally {
            remoteFolder.close()
        }
    }

    /**
     * @return Whether the connection can still be used.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun completeMessage(
        remoteFolder: Pop3Folder,
        backendFolder: BackendFolder,
        messageServerId: String,
        listener: MessageCompletionListener,
    ): Boolean {
        val message = remoteFolder.getMessage(messageServerId)
        return try {
            remoteFolder.fetch(listOf(message), fetchProfileOf(BODY), null, 0)
            backendFolder.completeMessage(message)
            listener.onMessageCompleted(messageServerId)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generateSequence<Throwable>(e) { it.cause }.any { it is IOException }) throw e
            logger.error(TAG, e) { "Failed to complete a message" }
            listener.onMessageFailed(messageServerId)
            // After other errors, the rest of the message might not have been read.
            e is Pop3ErrorResponse
        } finally {
            message.deleteTemporaryFiles()
        }
    }
}
