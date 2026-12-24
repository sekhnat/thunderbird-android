package com.fsck.k9.controller

import app.k9mail.legacy.message.controller.MessageReference
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager

internal class ControllerMessageRemover(
    private val messagingController: MessagingController,
    private val accountManager: LegacyAccountManager,
    private val outboxFolderManager: OutboxFolderManager,
) : MessageRemover {
    override fun findRemovable(removal: MessageRemoval): MessageRemoval? {
        val messages = removal.messages.filter { isRemovable(it, removal) }
        if (messages.isEmpty()) return null

        return when (removal) {
            is MessageRemoval.Delete -> removal.copy(messages = messages)
            is MessageRemoval.Archive -> removal.copy(messages = messages)
            is MessageRemoval.Move -> removal.copy(messages = messages)
        }
    }

    private fun isRemovable(message: MessageReference, removal: MessageRemoval): Boolean {
        val account = accountManager.findById(message.accountId) ?: return false
        return when (removal) {
            is MessageRemoval.Delete -> true
            is MessageRemoval.Archive -> isMovable(message, account.archiveFolderId)
            is MessageRemoval.Move -> isMovable(message, removal.destinationFolderIds[message.accountId])
        }
    }

    private fun isMovable(message: MessageReference, destinationFolderId: FolderId?): Boolean {
        return destinationFolderId != null &&
            destinationFolderId != message.folderId &&
            messagingController.isMoveCapable(message)
    }

    /**
     * A message in the Outbox could be sent while waiting.
     */
    override fun canWait(removal: MessageRemoval): Boolean {
        val outboxFolderIds = removal.messages.map { it.accountId }.distinct()
            .associateWith { outboxFolderManager.getOutboxFolderIdSync(it) }
        return removal.messages.none { it.folderId == outboxFolderIds[it.accountId] }
    }

    override fun hide(removal: MessageRemoval) = messagingController.hideMessages(removal.messages)

    override fun show(removal: MessageRemoval) {
        findRemovable(removal)?.let { messagingController.showHiddenMessages(it.messages) }
    }

    override fun remove(removal: MessageRemoval) {
        // The account could have been removed while waiting
        findRemovable(removal)?.let { removeExisting(it) }
    }

    private fun removeExisting(removal: MessageRemoval) {
        // Messages that can't be removed for some reason must not stay hidden. The methods below hide the others again.
        messagingController.showHiddenMessages(removal.messages, notify = false)

        when (removal) {
            is MessageRemoval.Delete if removal.isThreads -> messagingController.deleteThreads(removal.messages)
            is MessageRemoval.Delete -> messagingController.deleteMessages(removal.messages)
            is MessageRemoval.Archive if removal.isThreads -> messagingController.archiveThreads(removal.messages)
            is MessageRemoval.Archive -> messagingController.archiveMessages(removal.messages)
            is MessageRemoval.Move -> move(removal)
        }
    }

    private fun move(removal: MessageRemoval.Move) {
        val messagesByFolder = removal.messages.groupBy { it.accountId to it.folderId }
        for ((source, messages) in messagesByFolder) {
            val (accountId, folderId) = source
            val destinationFolderId = removal.destinationFolderIds[accountId] ?: continue
            if (removal.isThreads) {
                messagingController.moveMessagesInThread(accountId, folderId, messages, destinationFolderId)
            } else {
                messagingController.moveMessages(accountId, folderId, messages, destinationFolderId)
            }
        }
    }
}
