package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.mail.Message
import kotlin.time.Instant
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.MessageId

/**
 * The messages of all accounts that are not sent yet.
 */
interface Outbox {
    /**
     * @param sendAt The earliest time to send the message, or `null` to send it as soon as possible.
     */
    fun add(accountId: AccountId, message: Message, plaintextSubject: String?, sendAt: Instant?): MessageId

    /**
     * Returns the messages that have to wait, and until when.
     */
    fun getWaitingMessages(accountId: AccountId): Map<MessageId, Instant>

    /**
     * Makes sure that a waiting message is not sent.
     *
     * @return `false` if it is too late.
     */
    fun hold(accountId: AccountId, messageId: MessageId): Boolean

    fun stopWaiting(accountId: AccountId, messageId: MessageId)

    fun stopWaiting(accountId: AccountId)

    /**
     * Sends all messages that don't have to wait, and returns when that is done.
     */
    suspend fun send(accountId: AccountId)

    /**
     * Moves a message to the Drafts folder.
     *
     * @param draft Used instead of the message in the Outbox.
     * @return The draft, or `null` if the message is still in the Outbox.
     */
    fun moveToDrafts(accountId: AccountId, messageId: MessageId, draft: UndoDraft?): MessageReference?

    fun isFlagSet(messageReference: MessageReference, flag: Flag): Boolean

    fun setFlag(messageReference: MessageReference, flag: Flag, isSet: Boolean)
}
