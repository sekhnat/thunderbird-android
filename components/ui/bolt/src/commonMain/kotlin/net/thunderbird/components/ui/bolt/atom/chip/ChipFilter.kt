package net.thunderbird.components.ui.bolt.atom.chip

import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import net.thunderbird.components.ui.bolt.PreviewWithThemes
import net.thunderbird.components.ui.bolt.atom.icon.Icon
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextLabelLarge

/**
 * A small button that is either selected or not, to filter content.
 *
 * @param text The text of the chip.
 * @param selected Whether the chip is selected.
 * @param onClick The callback to be invoked when the chip is clicked.
 * @param modifier The [Modifier] to be applied to the chip.
 * @param enabled Whether the chip can be clicked.
 * @param trailingIcon The icon displayed after the text, e.g. an arrow if the chip opens a menu.
 */
@Composable
fun ChipFilter(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { TextLabelLarge(text = text, overflow = TextOverflow.Ellipsis, maxLines = 1) },
        modifier = modifier,
        enabled = enabled,
        trailingIcon = trailingIcon?.let { { Icon(imageVector = it) } },
    )
}

@Composable
@Preview(showBackground = true)
internal fun ChipFilterPreview() {
    PreviewWithThemes {
        ChipFilter(
            text = "Filter",
            selected = false,
            onClick = {},
        )
    }
}

@Composable
@Preview(showBackground = true)
internal fun ChipFilterSelectedPreview() {
    PreviewWithThemes {
        ChipFilter(
            text = "Filter",
            selected = true,
            onClick = {},
        )
    }
}

@Composable
@Preview(showBackground = true)
internal fun ChipFilterTrailingIconPreview() {
    PreviewWithThemes {
        ChipFilter(
            text = "Filter",
            selected = false,
            onClick = {},
            trailingIcon = Icons.Outlined.ExpandMore,
        )
    }
}
