package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.internet.MimeMessage
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.MessageId
import net.thunderbird.feature.mail.message.MessageIdFactory

class MessageSenderTest {
    private val outbox = FakeOutbox()
    private val undoDraftStore = InMemoryUndoDraftStore()
    private val scheduler = FakeSendScheduler()
    private val notifier = FakeUnsentMessageNotifier()
    private val conditions = FakeSendConditions()

    @Test
    fun `should send a message right away when there is no waiting time`() = runSenderTest { testSubject ->
        conditions.waitingTime = Duration.ZERO

        val result = testSubject.send(createMessage())
        runCurrent()

        assertThat(result).isTrue()
        assertThat(outbox.sent).containsExactly("Subject")
        assertThat(testSubject.barMessage.value).isNull()
        assertThat(undoDraftStore.drafts.keys).isEmpty()
    }

    @Test
    fun `should send a message after the waiting time`() = runSenderTest { testSubject ->
        testSubject.send(createMessage())

        advanceTimeBy(10.seconds)
        assertThat(outbox.sent).isEmpty()
        assertThat(testSubject.barMessage.value?.subject).isEqualTo("Subject")

        advanceTimeBy(1.milliseconds)
        assertThat(outbox.sent).containsExactly("Subject")
        assertThat(testSubject.barMessage.value).isNull()
        assertThat(undoDraftStore.drafts.keys).isEmpty()
    }

    @Test
    fun `should schedule sending in case the app is closed`() = runSenderTest { testSubject ->
        testSubject.send(createMessage())
        advanceTimeBy(4.seconds)
        testSubject.send(createMessage())

        // The first message must not wait longer because of the second one
        assertThat(scheduler.delays).containsExactly(10.seconds, 6.seconds)
    }

    @Test
    fun `should send waiting messages when the scheduler calls after the app was closed`() = runSenderTest { _ ->
        val messageId = outbox.add(ACCOUNT_ID, createMimeMessage("due"), null, now)
        outbox.add(ACCOUNT_ID, createMimeMessage("later"), null, now + 1.minutes)
        undoDraftStore.save(ACCOUNT_ID, messageId, UNDO_DRAFT)
        val testSubject = createTestSubject()

        testSubject.sendWaitingMessages(ACCOUNT_ID)

        assertThat(outbox.sent).containsExactly("due")
        assertThat(undoDraftStore.drafts.keys).isEmpty()
        assertThat(scheduler.delays).containsExactly(1.minutes)
    }

    @Test
    fun `should wait for a connection instead of trying to send without one`() = runSenderTest { testSubject ->
        conditions.isConnected = false
        testSubject.send(createMessage())

        advanceTimeBy(11.seconds)

        assertThat(outbox.sent).isEmpty()
        assertThat(scheduler.delays.last()).isEqualTo(Duration.ZERO)
    }

    @Test
    fun `undo should turn the message into a draft and never send it`() = runSenderTest { testSubject ->
        testSubject.send(createMessage())
        val messageId = checkNotNull(testSubject.barMessage.value).messageId

        val result = testSubject.undo(ACCOUNT_ID, messageId)
        advanceTimeBy(1.minutes)
        testSubject.sendWaitingMessages(ACCOUNT_ID)

        assertThat(result).isEqualTo(MessageSender.UndoResult.Success(DRAFT_REFERENCE, Flag.ANSWERED))
        assertThat(outbox.draftsUsed.map { it?.message?.subject }).containsExactly("Draft")
        assertThat(outbox.sent).isEmpty()
        assertThat(testSubject.barMessage.value).isNull()
        assertThat(undoDraftStore.drafts.keys).isEmpty()
    }

    @Test
    fun `undo should only remove a mark that was set because of the message`() = runSenderTest { testSubject ->
        testSubject.send(createMessage())
        assertThat(outbox.flags).isEqualTo(setOf(Flag.ANSWERED))
        testSubject.undo(ACCOUNT_ID, checkNotNull(testSubject.barMessage.value).messageId)
        assertThat(outbox.flags).isEmpty()

        outbox.flags += Flag.ANSWERED
        testSubject.send(createMessage())
        testSubject.undo(ACCOUNT_ID, checkNotNull(testSubject.barMessage.value).messageId)
        assertThat(outbox.flags).isEqualTo(setOf(Flag.ANSWERED))
    }

    @Test
    fun `undo should fail after the message was sent`() = runSenderTest { testSubject ->
        testSubject.send(createMessage())
        val messageId = checkNotNull(testSubject.barMessage.value).messageId
        advanceTimeBy(11.seconds)

        val result = testSubject.undo(ACCOUNT_ID, messageId)

        assertThat(result).isEqualTo(MessageSender.UndoResult.TooLate)
        assertThat(outbox.draftsUsed).isEmpty()
    }

    @Test
    fun `undo should not send the message when there is no drafts folder`() = runSenderTest { testSubject ->
        outbox.hasDraftsFolder = false
        testSubject.send(createMessage())

        val result = testSubject.undo(ACCOUNT_ID, checkNotNull(testSubject.barMessage.value).messageId)
        advanceTimeBy(1.minutes)

        assertThat(result).isEqualTo(MessageSender.UndoResult.StillInOutbox)
        assertThat(outbox.sent).isEmpty()
    }

    @Test
    fun `sendNow should only send that message`() = runSenderTest { testSubject ->
        testSubject.send(createMessage("first"))
        val messageId = checkNotNull(testSubject.barMessage.value).messageId
        testSubject.send(createMessage("second"))

        testSubject.sendNow(ACCOUNT_ID, messageId)

        assertThat(outbox.sent).containsExactly("first")
        assertThat(testSubject.barMessage.value?.subject).isEqualTo("second")
    }

    @Test
    fun `sendAllNow should send all messages`() = runSenderTest { testSubject ->
        testSubject.send(createMessage("first"))
        testSubject.send(createMessage("second"))

        testSubject.sendAllNow(ACCOUNT_ID)

        assertThat(outbox.sent).containsExactly("first", "second")
        assertThat(testSubject.barMessage.value).isNull()
        assertThat(undoDraftStore.drafts.keys).isEmpty()
    }

    @Test
    fun `should show a notification while the app is not on the screen`() = runSenderTest { testSubject ->
        testSubject.setBarVisible(true)
        testSubject.send(createMessage())
        advanceTimeBy(3.seconds)
        assertThat(notifier.subjects).isEmpty()

        testSubject.setBarVisible(false)
        advanceTimeBy(1.seconds + 1.milliseconds)
        assertThat(notifier.subjects).containsExactly("Subject")

        advanceTimeBy(10.seconds)
        assertThat(notifier.subjects).isEmpty()
    }

    @Test
    fun `should show a notification for long waiting times even if the app is on the screen`() =
        runSenderTest { testSubject ->
            conditions.waitingTime = 5.minutes
            testSubject.setBarVisible(true)
            testSubject.send(createMessage())

            advanceTimeBy(2.seconds)
            assertThat(notifier.subjects).containsExactly("Subject")
            assertThat(testSubject.barMessage.value?.subject).isEqualTo("Subject")

            advanceTimeBy(10.seconds)
            assertThat(notifier.subjects).containsExactly("Subject")
            assertThat(testSubject.barMessage.value).isNull()
        }

    @Test
    fun `should tell when a message could not be saved`() = runSenderTest { testSubject ->
        outbox.isBroken = true

        val result = testSubject.send(createMessage())

        assertThat(result).isFalse()
        assertThat(outbox.flags).isEmpty()
        assertThat(testSubject.barMessage.value).isNull()
    }

    private val TestScope.now: Instant
        get() = Instant.fromEpochMilliseconds(currentTime)

    private fun runSenderTest(block: suspend TestScope.(MessageSender) -> Unit) = runTest {
        outbox.clock = createClock()
        val testSubject = createTestSubject()
        testSubject.init()
        block(testSubject)
    }

    private fun TestScope.createClock() = object : Clock {
        override fun now() = this@createClock.now
    }

    private fun TestScope.createTestSubject() = MessageSender(
        outbox = outbox,
        undoDraftStore = undoDraftStore,
        scheduler = scheduler,
        notifier = notifier,
        conditions = conditions,
        clock = createClock(),
        coroutineScope = backgroundScope,
        logger = TestLogger(),
    )

    private fun createMessage(subject: String = "Subject") = OutgoingMessage(
        accountId = ACCOUNT_ID,
        message = createMimeMessage(subject),
        plaintextSubject = null,
        draft = createMimeMessage("Draft"),
        relatedMessage = RELATED_MESSAGE,
        relatedFlag = Flag.ANSWERED,
    )

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val RELATED_MESSAGE = MessageReference(ACCOUNT_ID, FolderIdFactory.create(), "related")
        val DRAFT_REFERENCE = MessageReference(ACCOUNT_ID, FolderIdFactory.create(), "draft")
        val UNDO_DRAFT = UndoDraft(createMimeMessage("Draft"), null, null, null, null)

        fun createMimeMessage(subject: String): Message = MimeMessage.create().apply { setSubject(subject) }
    }

    private class FakeOutbox : Outbox {
        lateinit var clock: Clock
        val sent = mutableListOf<String?>()
        val flags = mutableSetOf<Flag>()
        val draftsUsed = mutableListOf<UndoDraft?>()
        var hasDraftsFolder = true
        var isBroken = false

        private val messages = linkedMapOf<MessageId, Message>()
        private val sendTimes = mutableMapOf<MessageId, Instant>()

        override fun add(
            accountId: AccountId,
            message: Message,
            plaintextSubject: String?,
            sendAt: Instant?,
        ): MessageId {
            check(!isBroken)
            val messageId = MessageIdFactory.create()
            messages[messageId] = message
            sendAt?.let { sendTimes[messageId] = it }
            return messageId
        }

        override fun getWaitingMessages(accountId: AccountId) =
            sendTimes.filterValues { it > clock.now() && it != Instant.DISTANT_FUTURE }

        override fun hold(accountId: AccountId, messageId: MessageId): Boolean {
            val isWaiting = messageId in getWaitingMessages(accountId)
            if (isWaiting) sendTimes[messageId] = Instant.DISTANT_FUTURE
            return isWaiting
        }

        override fun stopWaiting(accountId: AccountId, messageId: MessageId) {
            sendTimes -= messageId
        }

        override fun stopWaiting(accountId: AccountId) = sendTimes.clear()

        override suspend fun send(accountId: AccountId) {
            val dueMessages = messages.filterKeys { (sendTimes[it] ?: Instant.DISTANT_PAST) <= clock.now() }
            sent += dueMessages.values.map { it.subject }
            messages -= dueMessages.keys
        }

        override fun moveToDrafts(
            accountId: AccountId,
            messageId: MessageId,
            draft: UndoDraft?,
        ): MessageReference? {
            if (!hasDraftsFolder) return null
            draftsUsed += draft
            messages -= messageId
            return DRAFT_REFERENCE
        }

        override fun isFlagSet(messageReference: MessageReference, flag: Flag) = flag in flags

        override fun setFlag(messageReference: MessageReference, flag: Flag, isSet: Boolean) {
            check(messageReference == RELATED_MESSAGE)
            if (isSet) flags += flag else flags -= flag
        }
    }

    private class FakeSendConditions(
        override var isConnected: Boolean = true,
        override var waitingTime: Duration = 10.seconds,
    ) : SendConditions

    private class InMemoryUndoDraftStore : UndoDraftStore {
        val drafts = mutableMapOf<MessageId, UndoDraft>()

        override fun save(accountId: AccountId, messageId: MessageId, draft: UndoDraft) {
            drafts[messageId] = draft
        }

        override fun load(accountId: AccountId, messageId: MessageId) = drafts[messageId]

        override fun delete(accountId: AccountId, messageId: MessageId) {
            drafts -= messageId
        }

        override fun deleteOthers(accountId: AccountId, messageIds: Set<MessageId>) {
            drafts.keys.retainAll(messageIds)
        }
    }

    private class FakeSendScheduler : SendScheduler {
        val delays = mutableListOf<Duration>()

        override fun schedule(accountId: AccountId, delay: Duration) {
            delays += delay
        }
    }

    private class FakeUnsentMessageNotifier : UnsentMessageNotifier {
        var subjects = emptyList<String?>()

        override fun update(messages: List<UnsentMessage>) {
            subjects = messages.map { it.subject }
        }
    }
}
