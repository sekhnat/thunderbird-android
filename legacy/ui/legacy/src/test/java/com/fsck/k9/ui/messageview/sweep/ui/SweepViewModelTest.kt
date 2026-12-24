package com.fsck.k9.ui.messageview.sweep.ui

import app.cash.turbine.test
import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.fsck.k9.controller.MessageRemoval
import com.fsck.k9.controller.MessageSweeper
import com.fsck.k9.controller.SweepRange
import com.fsck.k9.controller.SweepableMessage
import com.fsck.k9.controller.SweepableMessages
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Destination
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Effect
import com.fsck.k9.ui.messageview.sweep.ui.SweepContract.Event
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val SENDER = "news@shop.example"
private val ACCOUNT_ID = AccountIdFactory.create()
private val FOLDER_ID = FolderIdFactory.create()
private val NOW = Instant.fromEpochSeconds(1_800_000_000)

@OptIn(ExperimentalCoroutinesApi::class)
class SweepViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val newest = createMessage("3", age = 1.days, isMovable = false)
    private val middle = createMessage("2", age = 5.days)
    private val oldest = createMessage("1", age = 30.days)
    private val testSubject = SweepViewModel(
        messageSweeper = FakeMessageSweeper(listOf(newest, middle, oldest)),
        clock = object : Clock {
            override fun now() = NOW
        },
    )

    @Before
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should show the number of messages and suggest to delete them`() = runTest(testDispatcher) {
        testSubject.event(Event.OnSweepClick(newest.reference, SENDER))

        val sweep = checkNotNull(testSubject.state.value.sweep)
        assertThat(sweep.destination).isNull()
        assertThat(sweep.messageCounts.toMap()).isEqualTo(
            mapOf(SweepRange.ALL to 3, SweepRange.ALL_BUT_NEWEST to 2, SweepRange.OLDER_THAN_10_DAYS to 1),
        )
        assertThat(sweep.messageCount).isEqualTo(3)
    }

    @Test
    fun `should delete the chosen messages`() = runTest(testDispatcher) {
        testSubject.event(Event.OnSweepClick(newest.reference, SENDER))
        testSubject.event(Event.OnRangeClick(SweepRange.ALL_BUT_NEWEST))

        testSubject.effect.test {
            testSubject.event(Event.OnConfirmClick)

            assertThat(awaitItem()).isEqualTo(
                Effect.Remove(
                    MessageRemoval.Delete(listOf(middle.reference, oldest.reference), isThreads = false),
                    isDisplayedMessageRemoved = false,
                ),
            )
        }
        assertThat(testSubject.state.value.sweep).isNull()
    }

    @Test
    fun `should only count and move messages that can be moved`() = runTest(testDispatcher) {
        val destination = Destination(FolderIdFactory.create(), "Archive")
        testSubject.event(Event.OnSweepClick(middle.reference, SENDER))
        testSubject.event(Event.OnFolderChosen(destination))
        assertThat(testSubject.state.value.sweep?.messageCount).isNotNull().isEqualTo(2)

        testSubject.effect.test {
            testSubject.event(Event.OnConfirmClick)

            assertThat(awaitItem()).isEqualTo(
                Effect.Remove(
                    MessageRemoval.Move(
                        messages = listOf(middle.reference, oldest.reference),
                        isThreads = false,
                        destinationFolderIds = mapOf(ACCOUNT_ID to destination.folderId),
                    ),
                    isDisplayedMessageRemoved = true,
                ),
            )
        }
    }

    @Test
    fun `should not remove anything after closing`() = runTest(testDispatcher) {
        testSubject.event(Event.OnSweepClick(newest.reference, SENDER))

        testSubject.effect.test {
            testSubject.event(Event.OnDismiss)
            testSubject.event(Event.OnConfirmClick)

            expectNoEvents()
        }
    }

    private fun createMessage(uid: String, age: Duration, isMovable: Boolean = true) =
        SweepableMessage(MessageReference(ACCOUNT_ID, FOLDER_ID, uid), date = NOW - age, isMovable)

    private class FakeMessageSweeper(private val messages: List<SweepableMessage>) : MessageSweeper {
        override suspend fun findMessages(accountId: AccountId, folderId: FolderId, senderAddress: String) =
            SweepableMessages(messages, isMovable = true, isDeletedPermanently = false)
    }
}
