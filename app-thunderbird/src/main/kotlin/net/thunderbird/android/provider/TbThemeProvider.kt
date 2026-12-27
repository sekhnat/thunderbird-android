package net.thunderbird.android.provider

import net.thunderbird.android.R
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeProvider
import app.k9mail.core.ui.legacy.theme2.thunderbird.R as ThemeR

internal class TbThemeProvider : ThemeProvider {
    override val appThemeResourceId = R.style.Theme_Thunderbird_DayNight
    override val appLightThemeResourceId = R.style.Theme_Thunderbird_Light
    override val appDarkThemeResourceId = R.style.Theme_Thunderbird_Dark
    override val dialogThemeResourceId = R.style.Theme_Thunderbird_DayNight_Dialog
    override val translucentDialogThemeResourceId = R.style.Theme_Thunderbird_DayNight_Dialog_Translucent
    override val accentOverlayResourceId = R.style.ThemeOverlay_Thunderbird_Accents

    override fun getColorOverlayResourceId(colorTheme: ColorTheme, theme: Theme): Int? = when (theme) {
        Theme.LIGHT -> getLightColorOverlayResourceId(colorTheme)
        Theme.DARK -> getDarkColorOverlayResourceId(colorTheme)
    }

    private fun getLightColorOverlayResourceId(colorTheme: ColorTheme): Int? = when (colorTheme) {
        ColorTheme.THUNDERBIRD, ColorTheme.WALLPAPER, ColorTheme.CUSTOM -> null
        ColorTheme.BLACK -> ThemeR.style.ThemeOverlay_Thunderbird_Black_Light
        ColorTheme.FOREST -> ThemeR.style.ThemeOverlay_Thunderbird_Forest_Light
        ColorTheme.PLUM -> ThemeR.style.ThemeOverlay_Thunderbird_Plum_Light
        ColorTheme.SEPIA -> ThemeR.style.ThemeOverlay_Thunderbird_Sepia_Light
        ColorTheme.HIGH_CONTRAST -> R.style.ThemeOverlay_Thunderbird_HighContrast_Light_Accents
    }

    private fun getDarkColorOverlayResourceId(colorTheme: ColorTheme): Int? = when (colorTheme) {
        ColorTheme.THUNDERBIRD, ColorTheme.WALLPAPER, ColorTheme.CUSTOM -> null
        ColorTheme.BLACK -> ThemeR.style.ThemeOverlay_Thunderbird_Black_Dark
        ColorTheme.FOREST -> ThemeR.style.ThemeOverlay_Thunderbird_Forest_Dark
        ColorTheme.PLUM -> ThemeR.style.ThemeOverlay_Thunderbird_Plum_Dark
        ColorTheme.SEPIA -> ThemeR.style.ThemeOverlay_Thunderbird_Sepia_Dark
        ColorTheme.HIGH_CONTRAST -> ThemeR.style.ThemeOverlay_Thunderbird_HighContrast_Dark
    }

    override fun getCornerOverlayResourceId(cornerStyle: CornerStyle): Int? = when (cornerStyle) {
        CornerStyle.SQUARE -> ThemeR.style.ThemeOverlay_Thunderbird_Corners_Square
        CornerStyle.STANDARD -> null
        CornerStyle.ROUND -> ThemeR.style.ThemeOverlay_Thunderbird_Corners_Round
    }

    override fun getFontOverlayResourceId(font: AppFont): Int? = when (font) {
        AppFont.SYSTEM -> null
        AppFont.SERIF -> ThemeR.style.ThemeOverlay_Thunderbird_Font_Serif
        AppFont.MONOSPACE -> ThemeR.style.ThemeOverlay_Thunderbird_Font_Monospace
    }
}
