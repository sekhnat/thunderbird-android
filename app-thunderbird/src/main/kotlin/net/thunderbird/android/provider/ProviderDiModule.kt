package net.thunderbird.android.provider

import com.fsck.k9.preferences.FilePrefixProvider
import net.thunderbird.android.launcher.TbLauncherIconManager
import net.thunderbird.core.android.common.provider.NotificationIconResourceProvider
import net.thunderbird.core.common.provider.AppNameProvider
import net.thunderbird.core.common.provider.BrandNameProvider
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.core.ui.theme.api.ThemeProvider
import net.thunderbird.feature.navigation.changelog.api.ChangelogConfigProvider
import net.thunderbird.feature.settings.theme.LauncherIconManager
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.binds
import org.koin.dsl.module

internal val providerDiModule = module {
    single {
        TbAppNameProvider(androidContext())
    } binds arrayOf(AppNameProvider::class, BrandNameProvider::class, FilePrefixProvider::class)

    single<ThemeProvider> { TbThemeProvider() }

    single<FeatureThemeProvider> {
        TbFeatureThemeProvider(themeManager = get(), themeConfigFactory = ThemeConfigFactory(themeManager = get()))
    }

    single<LauncherIconManager> { TbLauncherIconManager(context = androidContext()) }

    single<NotificationIconResourceProvider> {
        TbAppIconNotificationProvider()
    }

    single<ChangelogConfigProvider> {
        TbChangelogConfigProvider()
    }
}
