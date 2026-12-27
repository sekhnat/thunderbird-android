package net.thunderbird.feature.settings.theme.internal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.button.ButtonSegmentedSingleChoice
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle
import net.thunderbird.feature.settings.theme.internal.R
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Event
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.State

@Composable
internal fun ThemeSettingsContent(
    state: State,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.triple),
    ) {
        MailPreview()

        ColorSection(state = state, onEvent = onEvent)

        Section(title = stringResource(R.string.theme_settings_corners_title)) {
            ButtonSegmentedSingleChoice(
                onClick = { onEvent(Event.OnCornerStyleClick(it)) },
                options = CornerStyle.entries.toImmutableList(),
                optionTitle = { resources.getString(it.titleResId) },
                modifier = Modifier.fillMaxWidth(),
                selectedOption = state.appearance.cornerStyle,
            )
        }

        Section(title = stringResource(R.string.theme_settings_font_title)) {
            ButtonSegmentedSingleChoice(
                onClick = { onEvent(Event.OnFontClick(it)) },
                options = AppFont.entries.toImmutableList(),
                optionTitle = { resources.getString(it.titleResId) },
                modifier = Modifier.fillMaxWidth(),
                selectedOption = state.appearance.font,
            )
        }

        if (state.launcherIcons.isNotEmpty()) {
            Section(title = stringResource(R.string.theme_settings_launcher_icon_title)) {
                TextBodyMedium(text = stringResource(R.string.theme_settings_launcher_icon_description))
                LauncherIconSelection(
                    options = state.launcherIcons,
                    selected = state.launcherIcon,
                    onClick = { onEvent(Event.OnLauncherIconClick(it)) },
                )
            }
        }

        ButtonOutlined(
            text = stringResource(R.string.theme_settings_reset_action),
            onClick = { onEvent(Event.OnResetClick) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ColorSection(state: State, onEvent: (Event) -> Unit) {
    Section(title = stringResource(R.string.theme_settings_colors_title)) {
        ColorThemeSelection(
            options = state.colorThemes,
            selected = state.appearance.colorTheme,
            onClick = { onEvent(Event.OnColorThemeClick(it)) },
        )
        if (state.appearance.colorTheme == ColorTheme.CUSTOM) {
            CustomColorSelection(
                color = state.appearance.customColor,
                colorCode = state.colorCode,
                isColorCodeValid = state.isColorCodeValid,
                onEvent = onEvent,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default)) {
        TextTitleMedium(text = title, modifier = Modifier.semantics { heading() })
        content()
    }
}

@get:StringRes
private val CornerStyle.titleResId: Int
    get() = when (this) {
        CornerStyle.SQUARE -> R.string.theme_settings_corners_square
        CornerStyle.STANDARD -> R.string.theme_settings_corners_standard
        CornerStyle.ROUND -> R.string.theme_settings_corners_round
    }

@get:StringRes
private val AppFont.titleResId: Int
    get() = when (this) {
        AppFont.SYSTEM -> R.string.theme_settings_font_system
        AppFont.SERIF -> R.string.theme_settings_font_serif
        AppFont.MONOSPACE -> R.string.theme_settings_font_monospace
    }
