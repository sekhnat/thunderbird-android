package net.thunderbird.android.provider

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.manager.ThemeManager

internal class TbFeatureThemeProvider(
    private val themeManager: ThemeManager,
    private val themeConfigFactory: ThemeConfigFactory,
) : FeatureThemeProvider {
    @Composable
    override fun WithTheme(content: @Composable () -> Unit) {
        WithTheme(darkTheme = isSystemInDarkTheme(), content = content)
    }

    @Composable
    override fun WithTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val appearance by remember { themeManager.appearanceFlow }.collectAsState(themeManager.appearance)
        val themeConfig = remember(context, configuration, appearance, darkTheme) {
            themeConfigFactory.create(context, appearance, if (darkTheme) Theme.DARK else Theme.LIGHT)
        }

        BoltTheme(
            themeConfig = themeConfig,
            darkTheme = darkTheme,
            content = content,
        )
    }
}
