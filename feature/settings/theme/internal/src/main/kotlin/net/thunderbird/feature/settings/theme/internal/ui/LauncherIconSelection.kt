package net.thunderbird.feature.settings.theme.internal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.settings.theme.LauncherIcon
import net.thunderbird.feature.settings.theme.LauncherIconOption
import net.thunderbird.feature.settings.theme.internal.R

private val ICON_SIZE = 56.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LauncherIconSelection(
    options: ImmutableList<LauncherIconOption>,
    selected: LauncherIcon,
    onClick: (LauncherIcon) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier = modifier.selectableGroup()) {
        options.forEach { option ->
            LauncherIconButton(
                option = option,
                isSelected = option.icon == selected,
                onClick = { onClick(option.icon) },
            )
        }
    }
}

@Composable
private fun LauncherIconButton(option: LauncherIconOption, isSelected: Boolean, onClick: () -> Unit) {
    val name = stringResource(option.icon.titleResId)
    Box(
        modifier = Modifier
            .padding(BoltTheme.spacings.half)
            .size(ICON_SIZE)
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .background(colorResource(option.backgroundColorResourceId))
            .selectionBorder(isSelected, CircleShape),
    ) {
        Image(
            painter = painterResource(option.logoResourceId),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(BoltTheme.spacings.default),
        )
    }
}

@get:StringRes
private val LauncherIcon.titleResId: Int
    get() = when (this) {
        LauncherIcon.DEFAULT -> R.string.theme_settings_color_theme_thunderbird
        LauncherIcon.BLACK -> R.string.theme_settings_color_theme_black
        LauncherIcon.FOREST -> R.string.theme_settings_color_theme_forest
        LauncherIcon.PLUM -> R.string.theme_settings_color_theme_plum
        LauncherIcon.SEPIA -> R.string.theme_settings_color_theme_sepia
        LauncherIcon.HIGH_CONTRAST -> R.string.theme_settings_color_theme_high_contrast
    }
