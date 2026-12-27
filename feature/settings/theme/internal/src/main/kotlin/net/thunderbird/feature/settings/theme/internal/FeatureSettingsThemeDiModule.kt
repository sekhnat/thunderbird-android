package net.thunderbird.feature.settings.theme.internal

import net.thunderbird.feature.settings.theme.ThemeSettingsNavigation
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureSettingsThemeDiModule = module {
    single<ThemeSettingsNavigation> { DefaultThemeSettingsNavigation() }

    viewModel {
        ThemeSettingsViewModel(
            generalSettingsManager = get(),
            themeColorsProvider = get(),
            launcherIconManager = get(),
        )
    }
}
