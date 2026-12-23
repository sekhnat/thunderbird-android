package net.thunderbird.app.common.feature.search.index

import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.mailstore.QueuedSearchMessage
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.mailstore.SaveMessageDataCreator
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.search.index.SearchIndexSource

private const val TAG = "LegacySearchIndexSource"
private const val EXTRA_IS_CANCELED = "searchIndexCanceled"

internal class LegacySearchIndexSource(
    private val accountManager: LegacyAccountManager,
    private val messageStoreManager: MessageStoreManager,
    private val messagingController: MessagingController,
    private val saveMessageDataCreator: SaveMessageDataCreator,
    private val logger: Logger,
) : SearchIndexSource {
    override fun getAccountIds(): List<AccountId> = accountManager.findAll().map { it.id }

    override fun getCounts(accountId: AccountId): SearchIndexSource.Counts {
        val state = messageStoreManager.getMessageStore(accountId).getSearchIndexState()
        return SearchIndexSource.Counts(
            messageCount = state.messageCount,
            missingCount = state.missingCount,
            queuedCount = state.queuedCount,
            queueTotal = state.queueTotal,
        )
    }

    override fun queueAllMessages(accountId: AccountId) {
        messageStoreManager.getMessageStore(accountId).queueAllMessagesForSearchIndex()
    }

    override fun clearQueue(accountId: AccountId) {
        messageStoreManager.getMessageStore(accountId).clearSearchIndexQueue()
    }

    override fun indexNextMessages(accountId: AccountId, limit: Int): SearchIndexSource.IndexedMessages {
        val messageStore = messageStoreManager.getMessageStore(accountId)
        val messages = messageStore.getQueuedSearchMessages(limit)
        val texts = messages.associate { message ->
            // The text of messages that are missing after an upgrade is still in the old index. That is much faster.
            message.messageId to if (message.isMissing) null else readText(accountId, message)
        }
        if (texts.isNotEmpty()) messageStore.indexQueuedSearchMessages(texts)
        return SearchIndexSource.IndexedMessages(messages.size, missingCount = messages.count { it.isMissing })
    }

    override fun isCanceled(accountId: AccountId): Boolean {
        return messageStoreManager.getMessageStore(accountId).getExtraNumber(EXTRA_IS_CANCELED) == 1L
    }

    override fun setCanceled(accountId: AccountId, isCanceled: Boolean) {
        messageStoreManager.getMessageStore(accountId).setExtraNumber(EXTRA_IS_CANCELED, if (isCanceled) 1 else 0)
    }

    /**
     * Returns `null` if the text can't be read. Then the text that is already in the index is kept.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun readText(accountId: AccountId, message: QueuedSearchMessage): String? {
        return try {
            val localMessage = messagingController.loadMessage(accountId, message.folderId, message.messageServerId)
            saveMessageDataCreator.createTextForSearchIndex(localMessage)
        } catch (e: Exception) {
            // The message of the exception can contain the name of a folder.
            logger.warn(TAG) { "Failed to read the text of a message: ${e.javaClass.name}" }
            null
        }
    }
}
