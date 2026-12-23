package net.thunderbird.app.common.feature.mail.download

import android.content.Context
import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.MessageCompletionListener
import com.fsck.k9.controller.MessagingController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.IncompleteMessage
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompletionSource
import net.thunderbird.feature.mail.download.MessageCompletionSource.CompletionListener
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder
import net.thunderbird.feature.mail.folder.FolderId

internal class LegacyMessageCompletionSource(
    private val context: Context,
    private val messageStoreManager: MessageStoreManager,
    private val backendManager: BackendManager,
    private val messagingController: MessagingController,
    private val accountManager: LegacyAccountManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MessageCompletionSource {
    override suspend fun getIncompleteMessages(accountId: AccountId): List<IncompleteMessage> {
        return withContext(ioDispatcher) {
            val account = accountManager.findById(accountId)
            if (account == null || !backendManager.getBackend(accountId).supportsCompletingMessages) {
                return@withContext emptyList()
            }

            val messageStore = messageStoreManager.getMessageStore(accountId)
            val folderIds = messageStore
                .getFolders(excludeLocalOnly = true) { it.id.takeIf { _ -> it.isSyncEnabled || it.isPushEnabled } }
                .filterNotNull()
                .filter { it != account.spamFolderId && it != account.trashFolderId }
            messageStore.getIncompleteMessages(folderIds).map { IncompleteMessage(it.folderId, it.messageServerId) }
        }
    }

    override suspend fun completeMessages(
        accountId: AccountId,
        messages: MessagesInFolder,
        listener: CompletionListener,
    ) = withContext(ioDispatcher) {
        val folderServerId = messageStoreManager.getMessageStore(accountId)
            .getFolder(messages.folderId, FolderDetailsAccessor::serverId)
            ?: throw MailDownloadException.FolderFailed(cause = null)
        val backend = backendManager.getBackend(accountId)
        val backendListener = MessageCompletionListenerAdapter(accountId, messages.folderId, listener)

        translateExceptions {
            if (backend.supportsParallelConnections) {
                backend.completeMessages(folderServerId, messages.messageServerIds, backendListener)
            } else {
                runInMailQueue { backend.completeMessages(folderServerId, messages.messageServerIds, backendListener) }
            }
        }
    }

    override fun getFreeSpace(): Long = context.filesDir.usableSpace

    /**
     * Nothing else connects to the server while this is running.
     */
    private suspend fun runInMailQueue(block: suspend () -> Unit) {
        val job = currentCoroutineContext().job
        val result = CompletableDeferred<Unit>()
        messagingController.putBackground("completeMessages", null) {
            result.completeWith(runCatching { runBlocking(job) { block() } })
        }
        result.await()
    }

    private inner class MessageCompletionListenerAdapter(
        private val accountId: AccountId,
        private val folderId: FolderId,
        private val listener: CompletionListener,
    ) : MessageCompletionListener {
        override fun onBeforeMessage(messageServerId: String) = listener.onBeforeMessage(messageServerId)

        override fun onMessageCompleted(messageServerId: String) {
            // The message might be open.
            messagingController.listeners.forEach { it.loadMessageRemoteFinished(accountId, folderId, messageServerId) }
        }

        override fun onMessageFailed(messageServerId: String) = listener.onMessageFailed(messageServerId)
    }
}
