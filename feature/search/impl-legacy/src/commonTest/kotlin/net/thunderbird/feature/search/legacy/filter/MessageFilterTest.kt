package net.thunderbird.feature.search.legacy.filter

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import net.thunderbird.feature.search.legacy.LocalMessageSearch
import net.thunderbird.feature.search.legacy.SearchConditionTreeNode
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.api.SearchAttribute
import net.thunderbird.feature.search.legacy.api.SearchCondition
import net.thunderbird.feature.search.legacy.serialization.LocalMessageSearchSerializer
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause

class MessageFilterTest {
    private val folderCondition =
        SearchConditionTreeNode.Builder(
            SearchCondition(MessageSearchField.READ, SearchAttribute.EQUALS, "1"),
        ).build()

    @Test
    fun `should not be active without criteria`() {
        assertThat(MessageFilter().isActive).isFalse()
        assertThat(MessageFilter(isUnreadOnly = true).isActive).isTrue()
    }

    @Test
    fun `should not change the conditions without criteria`() {
        val result = MessageFilter().toSql()

        assertThat(result.selection).isEqualTo("read = ?")
    }

    @Test
    fun `should combine all criteria`() {
        val testSubject = MessageFilter(
            isUnreadOnly = true,
            isStarredOnly = true,
            isWithAttachmentsOnly = true,
            minimumSize = SizeFilter.OVER_5_MB,
        )

        val result = testSubject.toSql()

        assertThat(result.selection).isEqualTo(
            "((((read = ?) AND (read = ?)) AND (flagged = ?)) AND (attachment_count >= CAST(? AS INTEGER))) AND " +
                "((SELECT SUM(decoded_body_size) FROM message_parts WHERE root = messages.message_part_id) " +
                ">= CAST(? AS INTEGER))",
        )
        assertThat(result.selectionArgs).containsExactly("1", "0", "1", "1", "5242880")
    }

    @Test
    fun `should count the last days from the current day`() {
        val testSubject = MessageFilter(date = DateFilter.LastDays(7))

        val result = testSubject.toSql(today = LocalDate(2026, 3, 3))

        // 2026-02-25 in Karachi
        assertThat(result.selectionArgs).containsExactly("1", "1771959600000")
        assertThat(testSubject.dependsOnCurrentDate).isTrue()
    }

    @Test
    fun `should only match the current day for one day`() {
        val result = MessageFilter(date = DateFilter.LastDays(1)).toSql(today = LocalDate(2026, 3, 3))

        assertThat(result.selectionArgs).containsExactly("1", "1772478000000")
    }

    @Test
    fun `should include the last day of a range`() {
        val range = DateFilter.Range(LocalDate(2026, 3, 3), LocalDate(2026, 3, 3))
        val testSubject = MessageFilter(date = range)

        val result = testSubject.toSql(today = LocalDate(2026, 6, 1))

        assertThat(result.selection)
            .isEqualTo("((read = ?) AND (date >= CAST(? AS INTEGER))) AND (date < CAST(? AS INTEGER))")
        assertThat(result.selectionArgs).containsExactly("1", "1772478000000", "1772564400000")
        assertThat(testSubject.dependsOnCurrentDate).isFalse()
    }

    @Test
    fun `should keep the filter of a search`() {
        val filter = MessageFilter(
            isUnreadOnly = true,
            date = DateFilter.Range(LocalDate(2026, 1, 1), LocalDate(2026, 1, 31)),
            minimumSize = SizeFilter.OVER_1_MB,
        )
        val search = LocalMessageSearch().apply { this.filter = filter }

        val result = LocalMessageSearchSerializer.deserialize(LocalMessageSearchSerializer.serialize(search))

        assertThat(result.filter).isEqualTo(filter)
    }

    private fun MessageFilter.toSql(today: LocalDate = LocalDate(2026, 3, 3)): SqlWhereClause {
        val conditions = addTo(folderCondition, today, TimeZone.of("Asia/Karachi"))
        return SqlWhereClause.Builder().withConditions(conditions).build()
    }
}
