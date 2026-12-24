package com.fsck.k9.ui.messagelist

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import java.util.Calendar
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Test

private val TIME_ZONE = TimeZone.of("Asia/Karachi")

class MessageDateGrouperTest {

    @Test
    fun `should put the days before a Thursday in groups`() {
        // Thursday, the week starts on Monday, 2026-12-21
        val testSubject = createTestSubject(LocalDate(2026, 12, 24))

        val groups = listOf(
            LocalDate(2026, 12, 25),
            LocalDate(2026, 12, 24),
            LocalDate(2026, 12, 23),
            LocalDate(2026, 12, 22),
            LocalDate(2026, 12, 21),
            LocalDate(2026, 12, 20),
            LocalDate(2026, 12, 14),
            LocalDate(2026, 12, 13),
            LocalDate(2026, 12, 1),
            LocalDate(2026, 11, 30),
            LocalDate(2026, 11, 1),
            LocalDate(2026, 10, 31),
        ).map { testSubject.groupOf(it) }

        assertThat(groups).containsExactly(
            MessageDateGroup.TODAY,
            MessageDateGroup.TODAY,
            MessageDateGroup.YESTERDAY,
            MessageDateGroup.THIS_WEEK,
            MessageDateGroup.THIS_WEEK,
            MessageDateGroup.LAST_WEEK,
            MessageDateGroup.LAST_WEEK,
            MessageDateGroup.THIS_MONTH,
            MessageDateGroup.THIS_MONTH,
            MessageDateGroup.LAST_MONTH,
            MessageDateGroup.LAST_MONTH,
            MessageDateGroup.OLDER,
        )
    }

    @Test
    fun `should use the first day of the week of the device`() {
        val sunday = LocalDate(2026, 12, 20)

        assertThat(createTestSubject(LocalDate(2026, 12, 24), DayOfWeek.SUNDAY).groupOf(sunday))
            .isEqualTo(MessageDateGroup.THIS_WEEK)
        assertThat(createTestSubject(LocalDate(2026, 12, 24), DayOfWeek.MONDAY).groupOf(sunday))
            .isEqualTo(MessageDateGroup.LAST_WEEK)
    }

    @Test
    fun `should start with last week on the first day of a week and a year`() {
        // Friday, 2027-01-01, with a week that starts on Friday
        val testSubject = createTestSubject(LocalDate(2027, 1, 1), DayOfWeek.FRIDAY)

        assertThat(testSubject.groupOf(LocalDate(2026, 12, 31))).isEqualTo(MessageDateGroup.YESTERDAY)
        assertThat(testSubject.groupOf(LocalDate(2026, 12, 30))).isEqualTo(MessageDateGroup.LAST_WEEK)
        assertThat(testSubject.groupOf(LocalDate(2026, 12, 24))).isEqualTo(MessageDateGroup.LAST_MONTH)
        assertThat(testSubject.groupOf(LocalDate(2026, 11, 30))).isEqualTo(MessageDateGroup.OLDER)
    }

    @Test
    fun `should change the group at midnight of the device`() {
        val testSubject = createTestSubject(LocalDate(2026, 12, 24))

        assertThat(testSubject.groupOf(LocalDateTime(2026, 12, 24, 0, 0).toMillis())).isEqualTo(MessageDateGroup.TODAY)
        assertThat(testSubject.groupOf(LocalDateTime(2026, 12, 23, 23, 59).toMillis()))
            .isEqualTo(MessageDateGroup.YESTERDAY)
    }

    @Test
    fun `should convert the days of a calendar`() {
        val days = listOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.SATURDAY).map { it.toDayOfWeek() }

        assertThat(days).containsExactly(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.SATURDAY)
    }

    private fun createTestSubject(today: LocalDate, firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY) =
        MessageDateGrouper(today, TIME_ZONE, firstDayOfWeek)

    private fun MessageDateGrouper.groupOf(date: LocalDate): MessageDateGroup {
        return groupOf(LocalDateTime(date, LocalTime(hour = 12, minute = 0)).toMillis())
    }

    private fun LocalDateTime.toMillis(): Long = toInstant(TIME_ZONE).toEpochMilliseconds()
}
