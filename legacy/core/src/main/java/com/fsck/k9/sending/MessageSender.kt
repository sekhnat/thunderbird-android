package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.MessageId

private const val TAG = "MessageSender"

/** Messages that wait longer than that get a notification in any case. */
private val MAX_BAR_TIME = 30.seconds

/** How long the app itself offers to undo sending messages that wait longer. */
private val SHORT_BAR_TIME = 10.seconds

/** Avoids a notification that disappears immediately while the user returns from the composer to the message list. */
private val NOTIFICATION_DELAY = 1.seconds

/**
 * Sends messages, but waits for a moment before that if the user wants to be able to undo it.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class MessageSender(
    private val outbox: Outbox,
    private val undoDraftStore: UndoDraftStore,
    private val scheduler: SendScheduler,
    private val notifier: UnsentMessageNotifier,
    private val conditions: SendConditions,
    private val clock: Clock,
    private val coroutineScope: CoroutineScope,
    private val logger: Logger,
) {
    private val unsentMessages = MutableStateFlow<List<UnsentMessage>>(emptyList())
    private val isBarVisible = MutableStateFlow(false)
    private val _barMessage = MutableStateFlow<UnsentMessage?>(null)

    /**
     * The message for which the app itself should offer to undo sending.
     */
    val barMessage: StateFlow<UnsentMessage?> = _barMessage.asStateFlow()

    fun init() {
        coroutineScope.launch {
            combine(unsentMessages, barMessage, isBarVisible) { messages, barMessage, isBarVisible ->
                messages.filterNot { isBarVisible && it == barMessage && it.waitingTime <= MAX_BAR_TIME }
            }.distinctUntilChanged().collectLatest { messages ->
                delay(NOTIFICATION_DELAY)
                notifier.update(messages)
            }
        }
    }

    /**
     * Whether the app is on the screen and displays [barMessage].
     */
    fun setBarVisible(isVisible: Boolean) {
        isBarVisible.value = isVisible
    }

    /**
     * @return `false` if the message could not be saved in the Outbox. In this case it won't be sent.
     */
    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    fun send(outgoingMessage: OutgoingMessage): Boolean {
        val accountId = outgoingMessage.accountId
        val waitingTime = conditions.waitingTime
        val sendAt = if (waitingTime.isPositive()) clock.now() + waitingTime else null
        val messageId = try {
            outbox.add(accountId, outgoingMessage.message, outgoingMessage.plaintextSubject, sendAt)
        } catch (e: Exception) {
            logger.error(TAG, e) { "Failed to save a message in the Outbox" }
            return false
        }

        val changedFlag = markRelatedMessage(outgoingMessage)
        if (sendAt == null) {
            coroutineScope.launch { sendIfConnected(accountId) }
            return true
        }

        saveDraft(messageId, outgoingMessage, changedFlag)
        val unsentMessage = UnsentMessage(
            accountId = accountId,
            messageId = messageId,
            subject = outgoingMessage.plaintextSubject ?: outgoingMessage.message.subject,
            sendAt = sendAt,
            waitingTime = waitingTime,
        )
        unsentMessages.update { it + unsentMessage }
        _barMessage.value = unsentMessage
        scheduleNext(accountId)
        coroutineScope.launch { waitAndSend(unsentMessage) }
        coroutineScope.launch {
            delay(if (waitingTime <= MAX_BAR_TIME) waitingTime else SHORT_BAR_TIME)
            _barMessage.compareAndSet(unsentMessage, null)
        }
        return true
    }

    private suspend fun waitAndSend(message: UnsentMessage) {
        delay(message.sendAt - clock.now())
        if (message !in unsentMessages.value) return

        finishWaiting(message.accountId, message.messageId)
        sendIfConnected(message.accountId)
    }

    /**
     * Doesn't try to send messages without a connection, because the number of attempts is limited.
     */
    private suspend fun sendIfConnected(accountId: AccountId) {
        if (conditions.isConnected) {
            outbox.send(accountId)
        } else {
            scheduler.schedule(accountId, Duration.ZERO)
        }
    }

    /**
     * Sends a waiting message right away.
     */
    suspend fun sendNow(accountId: AccountId, messageId: MessageId) {
        outbox.stopWaiting(accountId, messageId)
        finishWaiting(accountId, messageId)
        sendIfConnected(accountId)
    }

    /**
     * Sends all messages of the account right away.
     */
    suspend fun sendAllNow(accountId: AccountId) {
        outbox.stopWaiting(accountId)
        unsentMessages.value.filter { it.accountId == accountId }.forEach { finishWaiting(accountId, it.messageId) }
        undoDraftStore.deleteOthers(accountId, emptySet())
        outbox.send(accountId)
    }

    /**
     * Sends the messages that have waited long enough. Called by the [SendScheduler].
     */
    suspend fun sendWaitingMessages(accountId: AccountId) {
        outbox.send(accountId)
        undoDraftStore.deleteOthers(accountId, outbox.getWaitingMessages(accountId).keys)
        scheduleNext(accountId)
    }

    private fun scheduleNext(accountId: AccountId) {
        val nextTime = outbox.getWaitingMessages(accountId).values.minOrNull() ?: return
        scheduler.schedule(accountId, (nextTime - clock.now()).coerceAtLeast(Duration.ZERO))
    }

    /**
     * Turns a waiting message into a draft.
     */
    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    fun undo(accountId: AccountId, messageId: MessageId): UndoResult {
        val isHeld = outbox.hold(accountId, messageId)
        val undoDraft = if (isHeld) undoDraftStore.load(accountId, messageId) else null
        finishWaiting(accountId, messageId, isDraftNeeded = isHeld)
        if (!isHeld) return UndoResult.TooLate

        val draftReference = try {
            outbox.moveToDrafts(accountId, messageId, undoDraft)
        } catch (e: Exception) {
            logger.error(TAG, e) { "Failed to move a message from the Outbox to the Drafts folder" }
            null
        } ?: return UndoResult.StillInOutbox

        undoDraftStore.delete(accountId, messageId)
        if (undoDraft?.relatedMessage != null && undoDraft.changedFlag != null) {
            outbox.setFlag(undoDraft.relatedMessage, undoDraft.changedFlag, false)
        }
        return UndoResult.Success(draftReference, undoDraft?.relatedFlag)
    }

    private fun finishWaiting(accountId: AccountId, messageId: MessageId, isDraftNeeded: Boolean = false) {
        unsentMessages.update { messages -> messages.filterNot { it.messageId == messageId } }
        _barMessage.update { message -> message?.takeIf { it.messageId != messageId } }
        if (!isDraftNeeded) undoDraftStore.delete(accountId, messageId)
    }

    /**
     * @return The flag that was not set before.
     */
    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    private fun markRelatedMessage(outgoingMessage: OutgoingMessage): Flag? {
        val relatedMessage = outgoingMessage.relatedMessage ?: return null
        val flag = outgoingMessage.relatedFlag ?: return null
        return try {
            flag.takeUnless { outbox.isFlagSet(relatedMessage, flag) }
                ?.also { outbox.setFlag(relatedMessage, flag, true) }
        } catch (e: Exception) {
            logger.error(TAG, e) { "Failed to mark a message as answered or forwarded" }
            null
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun saveDraft(messageId: MessageId, outgoingMessage: OutgoingMessage, changedFlag: Flag?) {
        val draft = UndoDraft(
            message = outgoingMessage.draft ?: return,
            plaintextSubject = outgoingMessage.plaintextSubject,
            relatedMessage = outgoingMessage.relatedMessage,
            relatedFlag = outgoingMessage.relatedFlag,
            changedFlag = changedFlag,
        )
        try {
            undoDraftStore.save(outgoingMessage.accountId, messageId, draft)
        } catch (e: Exception) {
            // The message in the Outbox can be used instead
            logger.error(TAG, e) { "Failed to save a draft of a message in the Outbox" }
        }
    }

    sealed interface UndoResult {
        /**
         * @property relatedFlag See [OutgoingMessage.relatedFlag].
         */
        data class Success(val draft: MessageReference, val relatedFlag: Flag?) : UndoResult

        data object TooLate : UndoResult

        /** The message won't be sent, but it could not be moved to the Drafts folder. */
        data object StillInOutbox : UndoResult
    }
}
