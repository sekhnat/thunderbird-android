package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.mail.Message
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId

/**
 * A message the user has finished writing.
 *
 * @property plaintextSubject The subject if the one in the message is encrypted.
 * @property draft The same message in a form that can be edited, or `null` if there is none.
 * @property relatedMessage The message this one is an answer to, or that is forwarded.
 * @property relatedFlag What the related message is marked with when this one is sent.
 */
data class OutgoingMessage(
    val accountId: AccountId,
    val message: Message,
    val plaintextSubject: String?,
    val draft: Message?,
    val relatedMessage: MessageReference?,
    val relatedFlag: Flag?,
)
