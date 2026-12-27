package net.thunderbird.android.provider

import android.content.Context
import androidx.annotation.AttrRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.google.android.material.color.MaterialColors
import net.thunderbird.components.ui.bolt.theme.ThemeColorScheme
import net.thunderbird.components.ui.bolt.theme.ThemeColorSchemeVariants
import net.thunderbird.components.ui.bolt.theme.ThemeConfig
import net.thunderbird.components.ui.bolt.theme.ThemeShapes
import net.thunderbird.components.ui.bolt.theme.ThemeTypography
import net.thunderbird.components.ui.bolt.theme.thunderbird.thunderbirdThemeConfig
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.manager.ThemeManager
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

/**
 * Creates the Compose version of the current look.
 *
 * The colors are read from the XML theme, so a color theme only needs to be defined once.
 */
internal class ThemeConfigFactory(
    private val themeManager: ThemeManager,
) {
    fun create(context: Context, appearance: ThemeAppearance, theme: Theme): ThemeConfig {
        val defaultConfig = thunderbirdThemeConfig

        return defaultConfig.copy(
            colors = if (appearance.colorTheme == ColorTheme.THUNDERBIRD) {
                defaultConfig.colors
            } else {
                createColors(context, defaultConfig.colors, theme)
            },
            shapes = when (appearance.cornerStyle) {
                CornerStyle.SQUARE -> squareShapes
                CornerStyle.STANDARD -> defaultConfig.shapes
                CornerStyle.ROUND -> roundShapes
            },
            typography = when (appearance.font) {
                AppFont.SYSTEM -> defaultConfig.typography
                AppFont.SERIF -> defaultConfig.typography.withFontFamily(FontFamily.Serif)
                AppFont.MONOSPACE -> defaultConfig.typography.withFontFamily(FontFamily.Monospace)
            },
        )
    }

    private fun createColors(
        context: Context,
        defaultColors: ThemeColorSchemeVariants,
        theme: Theme,
    ): ThemeColorSchemeVariants {
        val themedContext = themeManager.createThemedContext(context, theme)
        return when (theme) {
            Theme.LIGHT -> defaultColors.copy(light = defaultColors.light.withColorsOf(themedContext))
            Theme.DARK -> defaultColors.copy(dark = defaultColors.dark.withColorsOf(themedContext))
        }
    }
}

/**
 * The info, success and warning colors have a fixed meaning, so they are the same in all color themes.
 */
@Suppress("LongMethod")
private fun ThemeColorScheme.withColorsOf(context: Context): ThemeColorScheme {
    fun color(@AttrRes attribute: Int) = Color(MaterialColors.getColor(context, attribute, "ThemeConfigFactory"))

    return copy(
        primary = color(AppCompatR.attr.colorPrimary),
        onPrimary = color(MaterialR.attr.colorOnPrimary),
        primaryContainer = color(MaterialR.attr.colorPrimaryContainer),
        onPrimaryContainer = color(MaterialR.attr.colorOnPrimaryContainer),

        secondary = color(MaterialR.attr.colorSecondary),
        onSecondary = color(MaterialR.attr.colorOnSecondary),
        secondaryContainer = color(MaterialR.attr.colorSecondaryContainer),
        onSecondaryContainer = color(MaterialR.attr.colorOnSecondaryContainer),

        tertiary = color(MaterialR.attr.colorTertiary),
        onTertiary = color(MaterialR.attr.colorOnTertiary),
        tertiaryContainer = color(MaterialR.attr.colorTertiaryContainer),
        onTertiaryContainer = color(MaterialR.attr.colorOnTertiaryContainer),

        error = color(AppCompatR.attr.colorError),
        onError = color(MaterialR.attr.colorOnError),
        errorContainer = color(MaterialR.attr.colorErrorContainer),
        onErrorContainer = color(MaterialR.attr.colorOnErrorContainer),

        surfaceDim = color(MaterialR.attr.colorSurfaceDim),
        surface = color(MaterialR.attr.colorSurface),
        surfaceBright = color(MaterialR.attr.colorSurfaceBright),
        onSurface = color(MaterialR.attr.colorOnSurface),
        onSurfaceVariant = color(MaterialR.attr.colorOnSurfaceVariant),

        surfaceContainerLowest = color(MaterialR.attr.colorSurfaceContainerLowest),
        surfaceContainerLow = color(MaterialR.attr.colorSurfaceContainerLow),
        surfaceContainer = color(MaterialR.attr.colorSurfaceContainer),
        surfaceContainerHigh = color(MaterialR.attr.colorSurfaceContainerHigh),
        surfaceContainerHighest = color(MaterialR.attr.colorSurfaceContainerHighest),

        inverseSurface = color(MaterialR.attr.colorSurfaceInverse),
        inverseOnSurface = color(MaterialR.attr.colorOnSurfaceInverse),
        inversePrimary = color(MaterialR.attr.colorPrimaryInverse),

        outline = color(MaterialR.attr.colorOutline),
        outlineVariant = color(MaterialR.attr.colorOutlineVariant),
    )
}

// Keep the sizes in sync with the ones for XML layouts in theme_overlay_corners.xml
private val squareShapes = RoundedCornerShape(0.dp).let { shape ->
    ThemeShapes(
        extraSmall = shape,
        small = shape,
        medium = shape,
        large = shape,
        extraLarge = shape,
        full = shape,
    )
}

private val roundShapes = ThemeShapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private fun ThemeTypography.withFontFamily(fontFamily: FontFamily) = ThemeTypography(
    displayLarge = displayLarge.copy(fontFamily = fontFamily),
    displayMedium = displayMedium.copy(fontFamily = fontFamily),
    displaySmall = displaySmall.copy(fontFamily = fontFamily),
    headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
    headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
    headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
    titleLarge = titleLarge.copy(fontFamily = fontFamily),
    titleMedium = titleMedium.copy(fontFamily = fontFamily),
    titleSmall = titleSmall.copy(fontFamily = fontFamily),
    bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
    bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
    bodySmall = bodySmall.copy(fontFamily = fontFamily),
    labelLarge = labelLarge.copy(fontFamily = fontFamily),
    labelMedium = labelMedium.copy(fontFamily = fontFamily),
    labelSmall = labelSmall.copy(fontFamily = fontFamily),
)
