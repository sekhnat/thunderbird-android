package net.thunderbird.feature.mail.message.composer.internal.richtext

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.DropdownMenuBox
import net.thunderbird.components.ui.bolt.atom.chip.ChipFilter
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont

/**
 * The second row of the toolbar. The colors are displayed below it, so the keyboard stays open.
 */
@Composable
internal fun TextOptions(
    state: RichTextToolbarState,
    actions: RichTextToolbarActions,
    modifier: Modifier = Modifier,
) {
    var openPalette by rememberSaveable { mutableStateOf<TextAttribute?>(null) }

    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            FontAndSize(state, actions)
            PaletteButton(TextAttribute.COLOR, state, openPalette, onOpenPalette = { openPalette = it })
            PaletteButton(TextAttribute.HIGHLIGHT, state, openPalette, onOpenPalette = { openPalette = it })
            TextAlignment.entries.forEach { alignment ->
                FormatButton(
                    icon = alignment.icon,
                    label = alignment.label,
                    isSelected = alignment == state.alignment,
                    onClick = { actions.setAlignment(alignment) },
                )
            }
        }
        openPalette?.let { attribute ->
            val isHighlight = attribute == TextAttribute.HIGHLIGHT
            ColorPalette(
                colors = if (isHighlight) HIGHLIGHT_COLORS else TEXT_COLORS,
                selectedColor = state.attributes[attribute],
                noColorLabel = if (isHighlight) R.string.rich_text_color_none else R.string.rich_text_color_automatic,
                onColorClick = { actions.setAttribute(attribute, it) },
            )
        }
    }
}

@Composable
private fun PaletteButton(
    attribute: TextAttribute,
    state: RichTextToolbarState,
    openPalette: TextAttribute?,
    onOpenPalette: (TextAttribute?) -> Unit,
) {
    val isHighlight = attribute == TextAttribute.HIGHLIGHT
    FormatButton(
        icon = if (isHighlight) Icons.Outlined.FormatColorFill else Icons.Outlined.FormatColorText,
        label = if (isHighlight) R.string.rich_text_highlight_color_action else R.string.rich_text_text_color_action,
        isSelected = openPalette == attribute || attribute in state.attributes,
        onClick = { onOpenPalette(attribute.takeIf { it != openPalette }) },
    )
}

@Composable
private fun FontAndSize(state: RichTextToolbarState, actions: RichTextToolbarActions) {
    val defaultLabel = stringResource(R.string.rich_text_default_option)
    Row(
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        modifier = Modifier.padding(horizontal = BoltTheme.spacings.default),
    ) {
        val font = state.attributes[TextAttribute.FONT]?.let { fontOf(it) }
        MenuChip(
            text = font?.displayName ?: stringResource(R.string.rich_text_font_action),
            isSelected = font != null,
            options = (listOf(null) + TextFont.entries).toImmutableList(),
            onSelect = { actions.setAttribute(TextAttribute.FONT, it?.name) },
            optionToString = { it?.displayName ?: defaultLabel },
        )
        val size = state.attributes[TextAttribute.SIZE]
        MenuChip(
            text = size ?: stringResource(R.string.rich_text_size_action),
            isSelected = size != null,
            options = (listOf(null) + DefaultTextStyle.SIZES).toImmutableList(),
            onSelect = { actions.setAttribute(TextAttribute.SIZE, it?.toString()) },
            optionToString = { it?.toString() ?: defaultLabel },
        )
    }
}

/**
 * A chip that opens a menu.
 */
@Composable
internal fun <T> MenuChip(
    text: String,
    isSelected: Boolean,
    options: ImmutableList<T>,
    onSelect: (T) -> Unit,
    optionToString: (T) -> String,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    DropdownMenuBox(
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        options = options,
        onItemSelected = { option ->
            isExpanded = false
            onSelect(option)
        },
        optionToString = optionToString,
    ) {
        ChipFilter(
            text = text,
            selected = isSelected,
            onClick = { isExpanded = true },
            trailingIcon = Icons.Outlined.ExpandMore,
        )
    }
}

private val TextAlignment.icon: ImageVector
    get() = when (this) {
        TextAlignment.LEFT -> Icons.Outlined.FormatAlignLeft
        TextAlignment.CENTER -> Icons.Outlined.FormatAlignCenter
        TextAlignment.RIGHT -> Icons.Outlined.FormatAlignRight
    }

private val TextAlignment.label: Int
    get() = when (this) {
        TextAlignment.LEFT -> R.string.rich_text_align_left_action
        TextAlignment.CENTER -> R.string.rich_text_align_center_action
        TextAlignment.RIGHT -> R.string.rich_text_align_right_action
    }
