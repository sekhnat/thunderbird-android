package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.IncompleteMessage
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompletionSource
import net.thunderbird.feature.mail.download.MessageCompletionSource.CompletionListener
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder

internal class FakeMessageCompletionSource(
    private val onCompleted: (MessageReference) -> Unit,
) : MessageCompletionSource {
    val requests = mutableListOf<MessagesInFolder>()
    var exception: MailDownloadException? = null
    var freeBytes = Long.MAX_VALUE

    override suspend fun getIncompleteMessages(accountId: AccountId) = emptyList<IncompleteMessage>()

    override suspend fun completeMessages(
        accountId: AccountId,
        messages: MessagesInFolder,
        listener: CompletionListener,
    ) {
        requests += messages
        exception?.let { throw it }
        for (messageServerId in messages.messageServerIds) {
            if (!listener.onBeforeMessage(messageServerId)) return
            onCompleted(MessageReference(accountId, messages.folderId, messageServerId))
        }
    }

    override fun getFreeSpace() = freeBytes
}
