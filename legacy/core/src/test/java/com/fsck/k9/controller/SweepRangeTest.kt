package com.fsck.k9.controller

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEmpty
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.Test

private val ACCOUNT_ID = AccountIdFactory.create()
private val FOLDER_ID = FolderIdFactory.create()
private val NOW = Instant.fromEpochSeconds(1_800_000_000)

class SweepRangeTest {
    private val messages = listOf(
        createMessage("newest", age = 1.days),
        createMessage("10 days", age = 10.days),
        createMessage("older", age = 10.days + 1.seconds),
    )

    @Test
    fun `should select all messages`() {
        assertSelected(SweepRange.ALL, "newest", "10 days", "older")
    }

    @Test
    fun `should keep the newest message`() {
        assertSelected(SweepRange.ALL_BUT_NEWEST, "10 days", "older")
        assertThat(SweepRange.ALL_BUT_NEWEST.select(messages.take(1), NOW)).isEmpty()
    }

    @Test
    fun `should only select messages that are older than 10 days`() {
        assertSelected(SweepRange.OLDER_THAN_10_DAYS, "older")
    }

    private fun assertSelected(range: SweepRange, vararg uids: String) {
        assertThat(range.select(messages, NOW)).extracting { it.reference.uid }.containsExactly(*uids)
    }

    private fun createMessage(uid: String, age: Duration) =
        SweepableMessage(MessageReference(ACCOUNT_ID, FOLDER_ID, uid), date = NOW - age, isMovable = true)
}
