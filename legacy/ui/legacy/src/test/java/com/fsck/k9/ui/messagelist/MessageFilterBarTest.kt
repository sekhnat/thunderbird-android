package com.fsck.k9.ui.messagelist

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.k9mail.core.ui.compose.testing.ComposeTest
import app.k9mail.core.ui.compose.testing.onNodeWithText
import app.k9mail.core.ui.compose.testing.setContentWithTheme
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.ui.R
import net.thunderbird.feature.search.legacy.filter.DateFilter
import net.thunderbird.feature.search.legacy.filter.MessageFilter
import net.thunderbird.feature.search.legacy.filter.SizeFilter
import org.junit.Test

class MessageFilterBarTest : ComposeTest() {
    private val changes = mutableListOf<MessageFilter>()
    private var chooseDatesCount = 0

    @Test
    fun `should show which criteria are chosen`() {
        setContent(MessageFilter(isUnreadOnly = true))

        onNodeWithText(R.string.message_filter_unread).assertIsSelected()
        onNodeWithText(R.string.message_filter_starred).assertIsNotSelected()
        onNodeWithText(R.string.message_filter_date).assertIsNotSelected()
    }

    @Test
    fun `should add a criterion to the chosen ones`() {
        setContent(MessageFilter(isUnreadOnly = true))

        onNodeWithText(R.string.message_filter_attachments).performClick()

        assertThat(changes).containsExactly(MessageFilter(isUnreadOnly = true, isWithAttachmentsOnly = true))
    }

    @Test
    fun `should remove a chosen criterion`() {
        setContent(MessageFilter(isUnreadOnly = true, isStarredOnly = true))

        onNodeWithText(R.string.message_filter_starred).performClick()

        assertThat(changes).containsExactly(MessageFilter(isUnreadOnly = true))
    }

    @Test
    fun `should choose the last days from the menu`() {
        setContent(MessageFilter())

        onNodeWithText(R.string.message_filter_date).performScrollTo().performClick()
        onNodeWithText(R.string.message_filter_date_last_7_days).performClick()

        assertThat(changes).containsExactly(MessageFilter(date = DateFilter.LastDays(7)))
    }

    @Test
    fun `should ask for the dates without changing the filter`() {
        setContent(MessageFilter())

        onNodeWithText(R.string.message_filter_date).performScrollTo().performClick()
        onNodeWithText(R.string.message_filter_date_choose).performClick()

        assertThat(chooseDatesCount).isEqualTo(1)
        assertThat(changes).isEmpty()
    }

    @Test
    fun `should remove the size`() {
        setContent(MessageFilter(minimumSize = SizeFilter.OVER_5_MB))

        onNodeWithText("Over 5 MB").performScrollTo().assertIsSelected().performClick()
        onNodeWithText(R.string.message_filter_size_any).performClick()

        assertThat(changes).containsExactly(MessageFilter())
    }

    private fun onNodeWithText(text: String) = composeTestRule.onNode(hasText(text))

    private fun setContent(filter: MessageFilter) = setContentWithTheme {
        MessageFilterBar(
            filter = filter,
            onFilterChange = { changes.add(it) },
            onChooseDates = { chooseDatesCount++ },
        )
    }
}
