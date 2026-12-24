package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.mail.Message
import net.thunderbird.core.common.mail.Flag

/**
 * What is needed to continue to write a message that was about to be sent.
 *
 * @property changedFlag What the related message has been marked with because of this message.
 */
data class UndoDraft(
    val message: Message,
    val plaintextSubject: String?,
    val relatedMessage: MessageReference?,
    val relatedFlag: Flag?,
    val changedFlag: Flag?,
)
