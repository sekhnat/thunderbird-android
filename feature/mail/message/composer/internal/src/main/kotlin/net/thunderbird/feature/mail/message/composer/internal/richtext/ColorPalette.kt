package net.thunderbird.feature.mail.message.composer.internal.richtext

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.components.ui.bolt.atom.icon.Icon
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.composer.internal.R

private val BORDER_WIDTH = 1.dp
private val SELECTED_BORDER_WIDTH = 3.dp

internal class PaletteColor(val css: String, @param:StringRes val label: Int)

/** Colors that can be read on a white background. There is no black, because it can't be read in a dark theme. */
internal val TEXT_COLORS = persistentListOf(
    PaletteColor("#c00000", R.string.rich_text_color_dark_red),
    PaletteColor("#ff0000", R.string.rich_text_color_red),
    PaletteColor("#ed7d31", R.string.rich_text_color_orange),
    PaletteColor("#bf9000", R.string.rich_text_color_dark_yellow),
    PaletteColor("#00b050", R.string.rich_text_color_green),
    PaletteColor("#548235", R.string.rich_text_color_dark_green),
    PaletteColor("#008080", R.string.rich_text_color_teal),
    PaletteColor("#00b0f0", R.string.rich_text_color_light_blue),
    PaletteColor("#0070c0", R.string.rich_text_color_blue),
    PaletteColor("#1f4e79", R.string.rich_text_color_dark_blue),
    PaletteColor("#7030a0", R.string.rich_text_color_purple),
    PaletteColor("#d6409f", R.string.rich_text_color_pink),
    PaletteColor("#833c0b", R.string.rich_text_color_brown),
    PaletteColor("#7f7f7f", R.string.rich_text_color_gray),
    PaletteColor("#595959", R.string.rich_text_color_dark_gray),
)

/** Colors black text can be read on. */
internal val HIGHLIGHT_COLORS = persistentListOf(
    PaletteColor("#ffff00", R.string.rich_text_color_yellow),
    PaletteColor("#ffe599", R.string.rich_text_color_light_yellow),
    PaletteColor("#ffc000", R.string.rich_text_color_orange),
    PaletteColor("#f8cbad", R.string.rich_text_color_light_orange),
    PaletteColor("#ff9999", R.string.rich_text_color_light_red),
    PaletteColor("#f4b6d2", R.string.rich_text_color_pink),
    PaletteColor("#ff66ff", R.string.rich_text_color_magenta),
    PaletteColor("#d9c3ec", R.string.rich_text_color_light_purple),
    PaletteColor("#bdd7ee", R.string.rich_text_color_light_blue),
    PaletteColor("#00ffff", R.string.rich_text_color_turquoise),
    PaletteColor("#9fe0db", R.string.rich_text_color_teal),
    PaletteColor("#c6e0b4", R.string.rich_text_color_light_green),
    PaletteColor("#00ff00", R.string.rich_text_color_bright_green),
    PaletteColor("#d9d9d9", R.string.rich_text_color_light_gray),
    PaletteColor("#a6a6a6", R.string.rich_text_color_gray),
)

/**
 * A row of colors to choose from.
 *
 * @param selectedColor The CSS value of the current color, or `null` if there is none.
 * @param noColorLabel The name of the first option, which removes the color.
 */
@Composable
internal fun ColorPalette(
    colors: ImmutableList<PaletteColor>,
    selectedColor: String?,
    @StringRes noColorLabel: Int,
    onColorClick: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.horizontalScroll(rememberScrollState())) {
        ColorButton(
            color = null,
            label = stringResource(noColorLabel),
            isSelected = selectedColor == null,
            onClick = { onColorClick(null) },
        )
        colors.forEach { color ->
            ColorButton(
                color = RgbColor.parse(color.css)?.let { Color(it.argb) },
                label = stringResource(color.label),
                isSelected = selectedColor == color.css,
                onClick = { onColorClick(color.css) },
            )
        }
    }
}

@Composable
private fun ColorButton(
    color: Color?,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(BoltTheme.sizes.minTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                selected = isSelected
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(BoltTheme.sizes.iconLarge)
                .background(color ?: Color.Transparent, CircleShape)
                .border(
                    width = if (isSelected) SELECTED_BORDER_WIDTH else BORDER_WIDTH,
                    color = if (isSelected) BoltTheme.colors.primary else BoltTheme.colors.outline,
                    shape = CircleShape,
                ),
        ) {
            if (color == null) Icon(imageVector = Icons.Outlined.Close)
        }
    }
}
