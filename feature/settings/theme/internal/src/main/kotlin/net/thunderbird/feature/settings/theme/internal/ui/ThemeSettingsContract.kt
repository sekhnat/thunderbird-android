package net.thunderbird.feature.settings.theme.internal.ui

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.core.ui.theme.api.ThemeColors
import net.thunderbird.feature.settings.theme.LauncherIcon
import net.thunderbird.feature.settings.theme.LauncherIconOption

internal interface ThemeSettingsContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property colorCode The content of the text field for entering a color.
     * @property launcherIconToConfirm The icon to ask about before it is used, or `null` to not ask.
     */
    data class State(
        val appearance: ThemeAppearance = ThemeAppearance(),
        val colorThemes: ImmutableList<ColorThemeOption> = persistentListOf(),
        val colorCode: String = "",
        val launcherIcons: ImmutableList<LauncherIconOption> = persistentListOf(),
        val launcherIcon: LauncherIcon = LauncherIcon.DEFAULT,
        val launcherIconToConfirm: LauncherIcon? = null,
    ) {
        val isColorCodeValid: Boolean = parseColorCode(colorCode) != null
    }

    data class ColorThemeOption(
        val colorTheme: ColorTheme,
        val lightColors: ThemeColors,
        val darkColors: ThemeColors,
    )

    sealed interface Event {
        data class OnColorThemeClick(val colorTheme: ColorTheme) : Event
        data class OnColorClick(val color: Int) : Event
        data class OnColorCodeChange(val colorCode: String) : Event
        data object OnColorCodeApplyClick : Event
        data class OnCornerStyleClick(val cornerStyle: CornerStyle) : Event
        data class OnFontClick(val font: AppFont) : Event
        data class OnLauncherIconClick(val icon: LauncherIcon) : Event
        data object OnLauncherIconConfirmClick : Event
        data object OnLauncherIconDismissClick : Event
        data object OnResetClick : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data object NavigateBack : Effect
    }
}
