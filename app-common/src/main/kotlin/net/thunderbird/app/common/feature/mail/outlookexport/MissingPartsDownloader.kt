package net.thunderbird.app.common.feature.mail.outlookexport

import app.k9mail.legacy.mailstore.MessageStoreManager
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompletionSource
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.CompletionListener

private const val TAG = "MissingPartsDownloader"

/** Space that is left for other apps, and for the exported file. */
private const val MIN_FREE_SPACE = 500L * 1024 * 1024

/**
 * Completes messages that were only downloaded partially, before they are exported.
 */
internal class MissingPartsDownloader(
    private val messageStoreManager: MessageStoreManager,
    private val completionSource: MessageCompletionSource,
    private val logger: Logger,
) {
    /**
     * @throws MailDownloadException if there is no connection to the server.
     */
    suspend fun download(accountId: AccountId, folderIds: List<FolderId>, listener: CompletionListener) {
        val messages = messageStoreManager.getMessageStore(accountId).getIncompleteMessages(folderIds)
        listener.onStarted(messages.size)

        val coroutineContext = currentCoroutineContext()
        val completionListener = object : MessageCompletionSource.CompletionListener {
            override fun onBeforeMessage(messageServerId: String): Boolean {
                listener.onMessageProcessed()
                return coroutineContext.isActive && completionSource.getFreeSpace() > MIN_FREE_SPACE
            }

            override fun onMessageFailed(messageServerId: String) = Unit
        }
        messages.groupBy({ it.folderId }, { it.messageServerId }).forEach { (folderId, messageServerIds) ->
            try {
                completionSource
                    .completeMessages(accountId, MessagesInFolder(folderId, messageServerIds), completionListener)
            } catch (e: MailDownloadException.FolderFailed) {
                logger.warn(TAG, e) { "Failed to complete the messages of a folder" }
            }
        }
    }
}
