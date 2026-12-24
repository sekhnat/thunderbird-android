package com.fsck.k9.ui.messagelist

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.chip.ChipFilter
import net.thunderbird.components.ui.bolt.theme.BoltTheme

/**
 * Lets the user choose in which folder and in which part of the messages to search.
 */
@Composable
internal fun SearchFieldBar(
    selected: SearchFieldOption,
    onSelect: (SearchFieldOption) -> Unit,
    folderMenu: SearchFolderMenu,
    onFolderSelect: (SearchFolderOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedChipRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) {
        // Has no effect before the first layout, which happens after the effect was started
        withFrameNanos {}
        // Without a selected field the row starts with the button to choose a folder
        if (selected != SearchFieldOption.EVERYTHING) selectedChipRequester.bringIntoView()
    }

    Surface(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = BoltTheme.spacings.double),
            horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        ) {
            SearchFolderButton(menu = folderMenu, onSelect = onFolderSelect)
            SearchFieldOption.entries.forEach { option ->
                val isSelected = option == selected
                ChipFilter(
                    text = stringResource(option.labelResId),
                    selected = isSelected,
                    onClick = { if (!isSelected) onSelect(option) },
                    modifier = if (isSelected) Modifier.bringIntoViewRequester(selectedChipRequester) else Modifier,
                )
            }
        }
    }
}
