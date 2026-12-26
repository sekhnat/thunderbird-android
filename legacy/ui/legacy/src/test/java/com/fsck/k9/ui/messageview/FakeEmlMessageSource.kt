package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference

internal class FakeEmlMessageSource(private vararg val messages: EmlMessage) : EmlMessageSource {
    override suspend fun getMessage(reference: MessageReference) = messages.find { it.reference == reference }
}
