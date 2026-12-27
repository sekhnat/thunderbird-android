package net.thunderbird.components.ui.bolt.theme.thunderbird

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.components.ui.bolt.theme.ThemeColorSchemeVariants
import net.thunderbird.components.ui.bolt.theme.ThemeConfig
import net.thunderbird.components.ui.bolt.theme.ThemeImageVariants
import net.thunderbird.components.ui.bolt.theme.ThemeImages
import net.thunderbird.components.ui.bolt.theme.default.defaultThemeElevations
import net.thunderbird.components.ui.bolt.theme.default.defaultThemeShapes
import net.thunderbird.components.ui.bolt.theme.default.defaultThemeSizes
import net.thunderbird.components.ui.bolt.theme.default.defaultThemeSpacings
import net.thunderbird.components.ui.bolt.theme.default.defaultTypography
import net.thunderbird.components.ui.bolt.resources.Res
import net.thunderbird.components.ui.bolt.resources.bolt_thunderbird_logo

private val thunderbirdImages = ThemeImages(
    logo = Res.drawable.bolt_thunderbird_logo,
)

/**
 * The default look of Thunderbird. Can be copied to create a different look.
 */
val thunderbirdThemeConfig = ThemeConfig(
    colors = ThemeColorSchemeVariants(
        dark = darkThemeColorScheme,
        light = lightThemeColorScheme,
    ),
    elevations = defaultThemeElevations,
    images = ThemeImageVariants(
        light = thunderbirdImages,
        dark = thunderbirdImages,
    ),
    sizes = defaultThemeSizes,
    spacings = defaultThemeSpacings,
    shapes = defaultThemeShapes,
    typography = defaultTypography,
)

@Composable
fun ThunderbirdBoltTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    BoltTheme(
        themeConfig = thunderbirdThemeConfig,
        darkTheme = darkTheme,
        content = content,
    )
}
