package com.fsck.k9.storage.messages

import android.database.sqlite.SQLiteDatabase
import assertk.assertThat
import assertk.assertions.containsExactly
import com.fsck.k9.storage.RobolectricTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.search.legacy.LocalMessageSearch
import net.thunderbird.feature.search.legacy.filter.DateFilter
import net.thunderbird.feature.search.legacy.filter.MessageFilter
import net.thunderbird.feature.search.legacy.filter.SizeFilter
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val MEGABYTE = 1024 * 1024
private val TIME_ZONE = TimeZone.of("Asia/Karachi")
private val TODAY = LocalDate(2026, 3, 10)

class FilterMessagesTest : RobolectricTest() {
    private lateinit var sqliteDatabase: SQLiteDatabase
    private lateinit var testSubject: RetrieveMessageListOperations
    private var folderId = 0L

    @Before
    fun setUp() {
        sqliteDatabase = createDatabase()
        testSubject = RetrieveMessageListOperations(
            createLockableDatabaseMock(sqliteDatabase),
            AccountIdFactory.create(),
        )
        folderId = sqliteDatabase.createFolder()
    }

    @After
    fun tearDown() {
        sqliteDatabase.close()
    }

    @Test
    fun `should only return messages that match all criteria`() {
        createMessage("read")
        createMessage("unread", isUnread = true)
        createMessage("unread and starred", isUnread = true, isStarred = true)
        createMessage("all", isUnread = true, isStarred = true, attachmentCount = 2)

        val result = getMessages(
            MessageFilter(isUnreadOnly = true, isStarredOnly = true, isWithAttachmentsOnly = true),
        )

        assertThat(result).containsExactly("all")
    }

    @Test
    fun `should count days in the time zone of the device`() {
        createMessage("1: too old", date = LocalDateTime(2026, 3, 3, 23, 59))
        createMessage("2: first day", date = LocalDateTime(2026, 3, 4, 0, 0))
        createMessage("3: today", date = LocalDateTime(2026, 3, 10, 23, 59))

        assertThat(getMessages(MessageFilter(date = DateFilter.LastDays(7))))
            .containsExactly("2: first day", "3: today")
        assertThat(getMessages(MessageFilter(date = DateFilter.LastDays(1)))).containsExactly("3: today")
    }

    @Test
    fun `should include the whole last day of a range`() {
        createMessage("1", date = LocalDateTime(2026, 3, 1, 23, 59))
        createMessage("2", date = LocalDateTime(2026, 3, 2, 0, 0))
        createMessage("3", date = LocalDateTime(2026, 3, 3, 23, 59))
        createMessage("4", date = LocalDateTime(2026, 3, 4, 0, 0))

        val range = DateFilter.Range(LocalDate(2026, 3, 2), LocalDate(2026, 3, 3))

        assertThat(getMessages(MessageFilter(date = range))).containsExactly("2", "3")
    }

    @Test
    fun `should add up the size of all parts`() {
        createMessage("no parts")
        createMessage("small", partSizes = listOf(MEGABYTE - 1))
        createMessage("one large part", partSizes = listOf(100, 6 * MEGABYTE))
        createMessage("two parts", partSizes = listOf(MEGABYTE / 2, MEGABYTE / 2))

        assertThat(getMessages(MessageFilter(minimumSize = SizeFilter.OVER_1_MB)))
            .containsExactly("one large part", "two parts")
        assertThat(getMessages(MessageFilter(minimumSize = SizeFilter.OVER_5_MB))).containsExactly("one large part")
    }

    private fun createMessage(
        uid: String,
        isUnread: Boolean = false,
        isStarred: Boolean = false,
        attachmentCount: Int = 0,
        date: LocalDateTime = LocalDateTime(2026, 3, 10, 12, 0),
        partSizes: List<Int> = emptyList(),
    ) {
        val rootPartId = sqliteDatabase.createMessagePart()
        partSizes.forEach { size ->
            sqliteDatabase.createMessagePart(root = rootPartId.toInt(), decodedBodySize = size)
        }
        val messageId = sqliteDatabase.createMessage(
            folderId = folderId,
            uid = uid,
            read = !isUnread,
            flagged = isStarred,
            attachmentCount = attachmentCount,
            date = date.toInstant(TIME_ZONE).toEpochMilliseconds(),
            messagePartId = rootPartId,
        )
        sqliteDatabase.createThread(messageId)
    }

    private fun getMessages(filter: MessageFilter): List<String> {
        val conditions = filter.addTo(LocalMessageSearch().conditions, TODAY, TIME_ZONE)
        val clause = SqlWhereClause.Builder().withConditions(conditions).build()
        return testSubject.getMessages(clause.selection, clause.selectionArgs.toTypedArray(), sortOrder = "uid") {
            it.messageServerId
        }
    }
}
