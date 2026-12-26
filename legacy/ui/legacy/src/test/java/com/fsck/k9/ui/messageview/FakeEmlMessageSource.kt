package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference

/**
 * @property conversations Each email belongs to one conversation.
 */
internal class FakeEmlMessageSource(
    vararg conversations: List<EmlMessage>,
) : EmlMessageSource {
    private val conversations = conversations.map { it.toMutableList() }

    override suspend fun getMessages(reference: MessageReference, isThread: Boolean): List<EmlMessage> {
        val conversation = conversations.find { messages -> messages.any { it.reference == reference } }.orEmpty()
        return if (isThread) conversation.toList() else conversation.filter { it.reference == reference }
    }

    fun setCompleted(reference: MessageReference) = conversations.forEach { messages ->
        messages.replaceAll { if (it.reference == reference) it.copy(isIncomplete = false) else it }
    }
}
