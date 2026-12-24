package com.fsck.k9.ui.messagelist

import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.k9mail.core.ui.compose.testing.ComposeTest
import app.k9mail.core.ui.compose.testing.onNodeWithText
import app.k9mail.core.ui.compose.testing.setContentWithTheme
import assertk.assertThat
import assertk.assertions.containsExactly
import com.fsck.k9.ui.R
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

class SearchFieldBarTest : ComposeTest() {
    private val selectedOptions = mutableListOf<SearchFieldOption>()

    @Test
    fun `should show which field is selected`() {
        setContent(SearchFieldOption.SUBJECT)

        onNodeWithText(R.string.search_field_subject).assertIsSelected()
        onNodeWithText(R.string.search_field_everything).assertIsNotSelected()
    }

    @Test
    fun `should only report other fields than the selected one`() {
        setContent(SearchFieldOption.SUBJECT)

        onNodeWithText(R.string.search_field_subject).performClick()
        onNodeWithText(R.string.search_field_everything).performClick()

        assertThat(selectedOptions).containsExactly(SearchFieldOption.EVERYTHING)
    }

    @Test
    fun `should start with the folder in view`() {
        setContent(SearchFieldOption.EVERYTHING)

        onNodeWithText(R.string.search_folder_all).assertIsDisplayed()
        onNodeWithText(R.string.search_field_attachments).assertIsNotDisplayed()
    }

    @Test
    fun `should scroll to the selected field`() {
        setContent(SearchFieldOption.ATTACHMENTS)

        onNodeWithText(R.string.search_field_attachments).assertIsDisplayed()
    }

    private fun setContent(selected: SearchFieldOption) = setContentWithTheme {
        SearchFieldBar(
            selected = selected,
            onSelect = { selectedOptions.add(it) },
            folderMenu = SearchFolderMenu(selected = null, options = persistentListOf(SearchFolderOption.AllFolders)),
            onFolderSelect = {},
            modifier = Modifier.requiredWidth(120.dp),
        )
    }
}
