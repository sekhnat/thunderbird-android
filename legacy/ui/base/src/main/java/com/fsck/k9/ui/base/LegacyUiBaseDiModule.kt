package com.fsck.k9.ui.base

import com.fsck.k9.ui.base.locale.SystemLocaleManager
import net.thunderbird.core.ui.animation.manager.AnimationManager
import net.thunderbird.core.ui.animation.manager.DefaultAnimationManager
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider
import net.thunderbird.core.ui.theme.manager.ThemeManager
import org.koin.core.qualifier.named
import org.koin.dsl.binds
import org.koin.dsl.module
import net.thunderbird.core.ui.theme.api.ThemeManager as ThemeManagerApi

val legacyUiBaseDiModule = module {
    single {
        ThemeManager(
            context = get(),
            themeProvider = get(),
            generalSettingsManager = get(),
            appCoroutineScope = get(named("AppCoroutineScope")),
        )
    } binds arrayOf(ThemeManagerApi::class, ThemeColorsProvider::class)
    single<AnimationManager> {
        DefaultAnimationManager(visualSettingsPreferenceManager = get())
    }
    single { AppLanguageManager(systemLocaleManager = get(), displayCoreSettingsPreferenceManager = get()) }
    single { SystemLocaleManager(context = get(), logger = get()) }
}
