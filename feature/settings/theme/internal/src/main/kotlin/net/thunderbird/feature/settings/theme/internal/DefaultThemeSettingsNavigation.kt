package net.thunderbird.feature.settings.theme.internal

import androidx.navigation.NavGraphBuilder
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.settings.theme.ThemeSettingsNavigation
import net.thunderbird.feature.settings.theme.ThemeSettingsRoute
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsScreen

internal class DefaultThemeSettingsNavigation : ThemeSettingsNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (ThemeSettingsRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<ThemeSettingsRoute>(basePath = ThemeSettingsRoute.BASE_PATH) {
                ThemeSettingsScreen(onBack = onBack)
            }
        }
    }
}
