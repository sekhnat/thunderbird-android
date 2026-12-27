package net.thunderbird.feature.settings.theme.internal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.atom.text.TextLabelLarge
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.ui.theme.api.ThemeColors
import net.thunderbird.feature.settings.theme.internal.R
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.ColorThemeOption

private const val COLUMNS = 2
private val SWATCH_HEIGHT = 56.dp

@Composable
internal fun ColorThemeSelection(
    options: ImmutableList<ColorThemeOption>,
    selected: ColorTheme,
    onClick: (ColorTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
    ) {
        options.chunked(COLUMNS).forEach { rowOptions ->
            Row(horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default)) {
                rowOptions.forEach { option ->
                    ColorThemeItem(
                        option = option,
                        isSelected = option.colorTheme == selected,
                        onClick = { onClick(option.colorTheme) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(COLUMNS - rowOptions.size) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ColorThemeItem(
    option: ColorThemeOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(BoltTheme.shapes.medium)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .selectionBorder(isSelected, BoltTheme.shapes.medium),
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(SWATCH_HEIGHT)) {
            Swatch(colors = option.lightColors, modifier = Modifier.weight(1f))
            Swatch(colors = option.darkColors, modifier = Modifier.weight(1f))
        }
        TextLabelLarge(
            text = stringResource(option.colorTheme.titleResId),
            modifier = Modifier.padding(BoltTheme.spacings.default),
        )
    }
}

@Composable
private fun Swatch(colors: ThemeColors, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxHeight()
            .background(Color(colors.surface)),
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.half, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(colors.primary, colors.onSurface, colors.surfaceContainerHigh).forEach { color ->
            Box(
                modifier = Modifier
                    .size(BoltTheme.sizes.iconSmall)
                    .border(1.dp, Color(colors.outlineVariant), CircleShape)
                    .background(Color(color), CircleShape),
            )
        }
    }
}

@get:StringRes
private val ColorTheme.titleResId: Int
    get() = when (this) {
        ColorTheme.THUNDERBIRD -> R.string.theme_settings_color_theme_thunderbird
        ColorTheme.BLACK -> R.string.theme_settings_color_theme_black
        ColorTheme.FOREST -> R.string.theme_settings_color_theme_forest
        ColorTheme.PLUM -> R.string.theme_settings_color_theme_plum
        ColorTheme.SEPIA -> R.string.theme_settings_color_theme_sepia
        ColorTheme.HIGH_CONTRAST -> R.string.theme_settings_color_theme_high_contrast
        ColorTheme.WALLPAPER -> R.string.theme_settings_color_theme_wallpaper
        ColorTheme.CUSTOM -> R.string.theme_settings_color_theme_custom
    }
