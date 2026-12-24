package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.mail.FetchProfile
import com.fsck.k9.mail.Message
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStoreProvider
import com.fsck.k9.mailstore.OutboxStateRepository
import kotlin.coroutines.resume
import kotlin.time.Instant
import kotlinx.coroutines.suspendCancellableCoroutine
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager
import net.thunderbird.feature.mail.message.MessageId

@Suppress("TooManyFunctions")
internal class ControllerOutbox(
    private val messagingController: MessagingController,
    private val localStoreProvider: LocalStoreProvider,
    private val outboxFolderManager: OutboxFolderManager,
    private val accountManager: LegacyAccountManager,
) : Outbox {
    override fun add(
        accountId: AccountId,
        message: Message,
        plaintextSubject: String?,
        sendAt: Instant?,
    ): MessageId = messagingController.saveToOutbox(accountId, message, plaintextSubject, sendAt)

    override fun getWaitingMessages(accountId: AccountId): Map<MessageId, Instant> {
        // The account could have been removed in the meantime
        if (accountManager.findById(accountId) == null) return emptyMap()
        return getStateRepository(accountId).getWaitingMessages()
    }

    override fun hold(accountId: AccountId, messageId: MessageId): Boolean {
        if (accountManager.findById(accountId) == null) return false
        return getStateRepository(accountId).hold(messageId)
    }

    override fun stopWaiting(accountId: AccountId, messageId: MessageId) {
        if (accountManager.findById(accountId) != null) getStateRepository(accountId).stopWaiting(messageId)
    }

    override fun stopWaiting(accountId: AccountId) {
        if (accountManager.findById(accountId) != null) getStateRepository(accountId).stopWaiting()
    }

    override suspend fun send(accountId: AccountId) {
        if (accountManager.findById(accountId) == null) return

        messagingController.sendPendingMessages(accountId, null)
        suspendCancellableCoroutine { continuation ->
            // Commands with the same priority are executed in the order they were added
            messagingController.putBackground("sendPendingMessages finished", null) { continuation.resume(Unit) }
        }
    }

    @Suppress("ReturnCount")
    override fun moveToDrafts(accountId: AccountId, messageId: MessageId, draft: UndoDraft?): MessageReference? {
        val draftsFolderId = accountManager.findById(accountId)?.draftsFolderId ?: return null
        val outboxFolderId = outboxFolderManager.getOutboxFolderIdSync(accountId)
        val outboxFolder = getFolder(accountId, outboxFolderId)
        val outboxMessage = outboxFolder.getMessage(messageId) ?: return null

        val message = draft?.message ?: outboxMessage.also { outboxFolder.fetchBody(it) }
        val subject = draft?.plaintextSubject ?: outboxMessage.subject
        val draftId = messagingController.saveDraftOnDevice(accountId, message, subject) ?: return null
        outboxMessage.destroy()

        for (listener in messagingController.listeners) {
            listener.folderStatusChanged(accountId, outboxFolderId)
        }

        val draftUid = checkNotNull(getFolder(accountId, draftsFolderId).getMessageUidById(draftId))
        return MessageReference(accountId, draftsFolderId, draftUid)
    }

    override fun isFlagSet(messageReference: MessageReference, flag: Flag): Boolean {
        return getFolder(messageReference.accountId, messageReference.folderId)
            .getMessage(messageReference.uid)
            ?.isSet(flag) == true
    }

    override fun setFlag(messageReference: MessageReference, flag: Flag, isSet: Boolean) {
        messagingController.setFlag(
            messageReference.accountId,
            messageReference.folderId,
            messageReference.uid,
            flag,
            isSet,
        )
    }

    private fun getStateRepository(accountId: AccountId): OutboxStateRepository =
        localStoreProvider.getInstance(accountId).outboxStateRepository

    private fun getFolder(accountId: AccountId, folderId: FolderId): LocalFolder =
        localStoreProvider.getInstance(accountId).getFolder(folderId).apply { open() }

    private fun LocalFolder.fetchBody(message: LocalMessage) {
        val fetchProfile = FetchProfile().apply { add(FetchProfile.Item.BODY) }
        fetch(listOf(message), fetchProfile, null)
    }
}
