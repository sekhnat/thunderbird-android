package net.thunderbird.feature.mail.download.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.IncompleteMessage
import net.thunderbird.feature.mail.download.MessageCompletionSource
import net.thunderbird.feature.mail.download.MessageCompletionSource.CompletionListener
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder

internal class FakeMessageCompletionSource : MessageCompletionSource {
    val incompleteMessages = mutableListOf<IncompleteMessage>()
    val startedMessages = mutableListOf<String>()
    val batches = mutableListOf<MessagesInFolder>()
    var freeBytes = Long.MAX_VALUE

    /** Returns whether the message was completed. */
    var onDownload: suspend (IncompleteMessage) -> Boolean = { true }

    override suspend fun getIncompleteMessages(accountId: AccountId) = incompleteMessages.toList()

    override suspend fun completeMessages(
        accountId: AccountId,
        messages: MessagesInFolder,
        listener: CompletionListener,
    ) {
        batches += messages
        for (messageServerId in messages.messageServerIds) {
            if (!listener.onBeforeMessage(messageServerId)) return
            startedMessages += messageServerId
            val message = IncompleteMessage(messages.folderId, messageServerId)
            if (onDownload(message)) incompleteMessages -= message else listener.onMessageFailed(messageServerId)
        }
    }

    override fun getFreeSpace(): Long = freeBytes
}
