package net.thunderbird.feature.mail.message.composer.internal.richtext

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.atom.DropdownMenuBox
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.button.ButtonIconDefaults
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableSizeDialog

@Composable
internal fun RichTextToolbar(
    state: RichTextToolbarState,
    actions: RichTextToolbarActions,
    modifier: Modifier = Modifier,
) {
    var showLinkDialog by remember { mutableStateOf(false) }
    var showTableDialog by rememberSaveable { mutableStateOf(false) }
    var showTextOptions by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = BoltTheme.colors.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                FormatButton(
                    icon = Icons.Outlined.FormatSize,
                    label = R.string.rich_text_text_options_action,
                    isSelected = showTextOptions,
                    onClick = { showTextOptions = !showTextOptions },
                )
                if (state.pictureSources.isNotEmpty()) PictureButton(state.pictureSources, actions::addPictures)
                if (state.isTableSupported) {
                    FormatButton(
                        icon = Icons.Outlined.Table,
                        label = R.string.rich_text_table_action,
                        isSelected = false,
                        onClick = { showTableDialog = true },
                    )
                }
                StyleButtons(state, actions, onLinkClick = { showLinkDialog = true })
            }
            if (showTextOptions) TextOptions(state, actions)
        }
    }

    if (showTableDialog) {
        TableSizeDialog(
            onInsertClick = { rowCount, columnCount ->
                showTableDialog = false
                actions.insertTable(rowCount, columnCount)
            },
            onDismiss = { showTableDialog = false },
        )
    }
    if (showLinkDialog) {
        LinkDialog(
            currentUrl = state.linkUrl,
            onLinkChange = { url ->
                showLinkDialog = false
                actions.setLink(url)
            },
            onDismiss = { showLinkDialog = false },
        )
    }
}

@Composable
private fun RowScope.StyleButtons(
    state: RichTextToolbarState,
    actions: RichTextToolbarActions,
    onLinkClick: () -> Unit,
) {
    InlineStyle.entries.forEach { style ->
        FormatButton(
            icon = style.icon,
            label = style.label,
            isSelected = style in state.styles,
            onClick = { actions.toggleStyle(style) },
        )
    }
    FormatButton(
        icon = Icons.Outlined.Link,
        label = R.string.rich_text_link_action,
        isSelected = state.linkUrl != null,
        onClick = onLinkClick,
    )
    BlockStyle.entries.forEach { style ->
        FormatButton(
            icon = style.icon,
            label = style.label,
            isSelected = style == state.blockStyle,
            onClick = { actions.toggleBlockStyle(style) },
        )
    }
    FormatButton(
        icon = Icons.Outlined.FormatClear,
        label = R.string.rich_text_clear_formatting_action,
        isSelected = false,
        onClick = actions::clearFormatting,
    )
}

@Composable
private fun PictureButton(sources: ImmutableList<PictureSource>, onSourceClick: (PictureSource) -> Unit) {
    val resources = LocalResources.current
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    DropdownMenuBox(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        options = sources,
        onItemSelected = { source ->
            isExpanded = false
            onSourceClick(source)
        },
        optionToString = { source ->
            resources.getString(
                when (source) {
                    PictureSource.GALLERY -> R.string.rich_text_picture_gallery_option
                    PictureSource.CAMERA -> R.string.rich_text_picture_camera_option
                },
            )
        },
    ) {
        FormatButton(
            icon = Icons.Outlined.Image,
            label = R.string.rich_text_picture_action,
            isSelected = false,
            onClick = { if (sources.size == 1) onSourceClick(sources.single()) else isExpanded = true },
        )
    }
}

@Composable
internal fun FormatButton(
    icon: ImageVector,
    @StringRes label: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = if (isSelected) {
        ButtonIconDefaults.buttonIconColors(
            containerColor = BoltTheme.colors.secondaryContainer,
            contentColor = BoltTheme.colors.onSecondaryContainer,
        )
    } else {
        ButtonIconDefaults.buttonIconColors()
    }
    ButtonIcon(
        onClick = onClick,
        imageVector = icon,
        contentDescription = stringResource(label),
        colors = colors,
        modifier = modifier.semantics { selected = isSelected },
    )
}

private val InlineStyle.icon: ImageVector
    get() = when (this) {
        InlineStyle.BOLD -> Icons.Outlined.FormatBold
        InlineStyle.ITALIC -> Icons.Outlined.FormatItalic
        InlineStyle.UNDERLINE -> Icons.Outlined.FormatUnderlined
        InlineStyle.STRIKETHROUGH -> Icons.Outlined.FormatStrikethrough
    }

private val InlineStyle.label: Int
    get() = when (this) {
        InlineStyle.BOLD -> R.string.rich_text_bold_action
        InlineStyle.ITALIC -> R.string.rich_text_italic_action
        InlineStyle.UNDERLINE -> R.string.rich_text_underline_action
        InlineStyle.STRIKETHROUGH -> R.string.rich_text_strikethrough_action
    }

private val BlockStyle.icon: ImageVector
    get() = when (this) {
        BlockStyle.BULLETED_LIST -> Icons.Outlined.FormatListBulleted
        BlockStyle.NUMBERED_LIST -> Icons.Outlined.FormatListNumbered
        BlockStyle.QUOTE -> Icons.Outlined.FormatQuote
    }

private val BlockStyle.label: Int
    get() = when (this) {
        BlockStyle.BULLETED_LIST -> R.string.rich_text_bulleted_list_action
        BlockStyle.NUMBERED_LIST -> R.string.rich_text_numbered_list_action
        BlockStyle.QUOTE -> R.string.rich_text_quote_action
    }
