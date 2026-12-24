package com.fsck.k9.controller

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory

class UndoableMessageRemoverTest {
    private val messageRemover = FakeMessageRemover()

    @Test
    fun `should hide messages right away and remove them later`() = runTest {
        val testSubject = createTestSubject()

        testSubject.remove(REMOVAL_1)

        advanceTimeBy(UNDO_TIME - 1.milliseconds)
        assertThat(messageRemover.calls).containsExactly("hide 1")
        assertThat(testSubject.pendingRemoval.value?.removal).isEqualTo(REMOVAL_1)

        advanceUntilIdle()
        assertThat(messageRemover.calls).containsExactly("hide 1", "remove 1")
        assertThat(testSubject.pendingRemoval.value).isNull()
    }

    @Test
    fun `undo should show messages again and never remove them`() = runTest {
        val testSubject = createTestSubject()
        testSubject.remove(REMOVAL_1)

        testSubject.undo(checkNotNull(testSubject.pendingRemoval.value))
        advanceUntilIdle()

        assertThat(messageRemover.calls).containsExactly("hide 1", "show 1")
        assertThat(testSubject.pendingRemoval.value).isNull()
    }

    @Test
    fun `undo should do nothing when it is too late`() = runTest {
        val testSubject = createTestSubject()
        testSubject.remove(REMOVAL_1)
        val pending = checkNotNull(testSubject.pendingRemoval.value)
        advanceUntilIdle()

        testSubject.undo(pending)

        assertThat(messageRemover.calls).containsExactly("hide 1", "remove 1")
    }

    @Test
    fun `second removal should carry out the first one at once and have the full time`() = runTest {
        val testSubject = createTestSubject()
        testSubject.remove(REMOVAL_1)
        advanceTimeBy(UNDO_TIME - 1.seconds)

        testSubject.remove(REMOVAL_2)
        runCurrent()

        assertThat(messageRemover.calls).containsExactly("hide 1", "hide 2", "remove 1")

        advanceTimeBy(UNDO_TIME - 1.milliseconds)
        assertThat(testSubject.pendingRemoval.value).isNotNull()

        advanceUntilIdle()
        assertThat(messageRemover.calls).containsExactly("hide 1", "hide 2", "remove 1", "remove 2")
    }

    @Test
    fun `removing the same messages again after an undo should have the full time`() = runTest {
        val testSubject = createTestSubject()
        testSubject.remove(REMOVAL_1)
        advanceTimeBy(UNDO_TIME - 1.seconds)
        testSubject.undo(checkNotNull(testSubject.pendingRemoval.value))

        testSubject.remove(REMOVAL_1)
        advanceTimeBy(UNDO_TIME - 1.seconds)

        assertThat(messageRemover.calls).containsExactly("hide 1", "show 1", "hide 1")
    }

    @Test
    fun `finishPending should remove messages now and only once`() = runTest {
        val testSubject = createTestSubject()
        testSubject.remove(REMOVAL_1)

        testSubject.finishPending()

        assertThat(messageRemover.calls).containsExactly("hide 1", "remove 1")
        advanceUntilIdle()
        assertThat(messageRemover.calls).containsExactly("hide 1", "remove 1")
    }

    @Test
    fun `should not wait when that is not safe`() = runTest {
        val testSubject = createTestSubject()
        testSubject.remove(REMOVAL_1)
        messageRemover.canWait = false

        testSubject.remove(REMOVAL_2)

        assertThat(messageRemover.calls).containsExactly("hide 1", "remove 1", "remove 2")
        assertThat(testSubject.pendingRemoval.value).isNull()
    }

    @Test
    fun `should not offer to undo when there is nothing to remove`() = runTest {
        val testSubject = createTestSubject()
        messageRemover.isRemovable = false

        testSubject.remove(REMOVAL_1)

        assertThat(messageRemover.calls).isEmpty()
        assertThat(testSubject.pendingRemoval.value).isNull()
    }

    private fun TestScope.createTestSubject() = UndoableMessageRemover(messageRemover, this, UNDO_TIME)

    private class FakeMessageRemover : MessageRemover {
        val calls = mutableListOf<String>()
        var canWait = true
        var isRemovable = true

        override fun findRemovable(removal: MessageRemoval) = removal.takeIf { isRemovable }
        override fun canWait(removal: MessageRemoval) = canWait
        override fun hide(removal: MessageRemoval) = record("hide", removal)
        override fun show(removal: MessageRemoval) = record("show", removal)
        override fun remove(removal: MessageRemoval) = record("remove", removal)

        private fun record(name: String, removal: MessageRemoval) {
            calls += "$name ${removal.messages.single().uid}"
        }
    }

    private companion object {
        val UNDO_TIME = 5.seconds
        val ACCOUNT_ID = AccountIdFactory.create()
        val FOLDER_ID = FolderIdFactory.create()
        val REMOVAL_1 = createRemoval("1")
        val REMOVAL_2 = createRemoval("2")

        fun createRemoval(uid: String) =
            MessageRemoval.Delete(listOf(MessageReference(ACCOUNT_ID, FOLDER_ID, uid)), isThreads = false)
    }
}
