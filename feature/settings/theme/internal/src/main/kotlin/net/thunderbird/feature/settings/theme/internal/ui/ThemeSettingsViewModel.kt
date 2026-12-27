package net.thunderbird.feature.settings.theme.internal.ui

import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.preference.update
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider
import net.thunderbird.feature.settings.theme.LauncherIcon
import net.thunderbird.feature.settings.theme.LauncherIconManager
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.ColorThemeOption
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Effect
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Event
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.State

internal class ThemeSettingsViewModel(
    private val generalSettingsManager: GeneralSettingsManager,
    private val themeColorsProvider: ThemeColorsProvider,
    private val launcherIconManager: LauncherIconManager,
    backgroundDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : BaseViewModel<State, Event, Effect>(
    initialState = generalSettingsManager.getConfig().display.coreSettings.appearance.let { appearance ->
        State(
            appearance = appearance,
            colorCode = formatColorCode(appearance.customColor),
            launcherIcons = launcherIconManager.options.toImmutableList(),
            launcherIcon = launcherIconManager.getIcon(),
        )
    },
),
    ThemeSettingsContract.ViewModel {

    init {
        val appearanceFlow = generalSettingsManager.getConfigFlow()
            .map { settings -> settings.display.coreSettings.appearance }
            .distinctUntilChanged()

        appearanceFlow
            .onEach { appearance -> updateState { it.copy(appearance = appearance) } }
            .launchIn(viewModelScope)

        appearanceFlow
            .map { appearance -> appearance.customColor }
            .distinctUntilChanged()
            .map(::createColorThemeOptions)
            .flowOn(backgroundDispatcher)
            .onEach { options -> updateState { it.copy(colorThemes = options.toImmutableList()) } }
            .launchIn(viewModelScope)
    }

    override fun event(event: Event) {
        when (event) {
            is Event.OnColorThemeClick -> updateAppearance { it.copy(colorTheme = event.colorTheme) }

            is Event.OnColorClick -> useColor(event.color)

            is Event.OnColorCodeChange -> updateState { it.copy(colorCode = event.colorCode) }

            Event.OnColorCodeApplyClick -> parseColorCode(state.value.colorCode)?.let(::useColor)

            is Event.OnCornerStyleClick -> updateAppearance { it.copy(cornerStyle = event.cornerStyle) }

            is Event.OnFontClick -> updateAppearance { it.copy(font = event.font) }

            is Event.OnLauncherIconClick -> askToUseLauncherIcon(event.icon)

            Event.OnLauncherIconConfirmClick -> useLauncherIcon()

            Event.OnLauncherIconDismissClick -> updateState { it.copy(launcherIconToConfirm = null) }

            Event.OnResetClick -> {
                updateAppearance { ThemeAppearance() }
                updateState { it.copy(colorCode = formatColorCode(ThemeAppearance().customColor)) }
            }

            Event.OnBackClick -> emitEffect(Effect.NavigateBack)
        }
    }

    private fun useColor(color: Int) {
        updateState { it.copy(colorCode = formatColorCode(color)) }
        updateAppearance { it.copy(colorTheme = ColorTheme.CUSTOM, customColor = color) }
    }

    private fun askToUseLauncherIcon(icon: LauncherIcon) {
        if (icon != state.value.launcherIcon) {
            updateState { it.copy(launcherIconToConfirm = icon) }
        }
    }

    private fun useLauncherIcon() {
        val icon = state.value.launcherIconToConfirm ?: return
        launcherIconManager.setIcon(icon)
        updateState { it.copy(launcherIcon = icon, launcherIconToConfirm = null) }
    }

    private fun updateAppearance(update: (ThemeAppearance) -> ThemeAppearance) {
        generalSettingsManager.update { settings ->
            val coreSettings = settings.display.coreSettings
            settings.copy(
                display = settings.display.copy(
                    coreSettings = coreSettings.copy(appearance = update(coreSettings.appearance)),
                ),
            )
        }
    }

    private fun createColorThemeOptions(customColor: Int): List<ColorThemeOption> {
        return ColorTheme.entries
            .filter(themeColorsProvider::isAvailable)
            .map { colorTheme ->
                val appearance = ThemeAppearance(colorTheme = colorTheme, customColor = customColor)
                ColorThemeOption(
                    colorTheme = colorTheme,
                    lightColors = themeColorsProvider.getPreviewColors(appearance, Theme.LIGHT),
                    darkColors = themeColorsProvider.getPreviewColors(appearance, Theme.DARK),
                )
            }
    }
}
