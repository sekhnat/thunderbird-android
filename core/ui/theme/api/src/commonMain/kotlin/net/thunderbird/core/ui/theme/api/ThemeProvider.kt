package net.thunderbird.core.ui.theme.api

import androidx.annotation.StyleRes
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle

interface ThemeProvider {
    @get:StyleRes
    val appThemeResourceId: Int

    @get:StyleRes
    val appLightThemeResourceId: Int

    @get:StyleRes
    val appDarkThemeResourceId: Int

    @get:StyleRes
    val dialogThemeResourceId: Int

    @get:StyleRes
    val translucentDialogThemeResourceId: Int

    /**
     * Adapts the colors that aren't part of the Material color roles. It is applied with all color themes except
     * [ColorTheme.THUNDERBIRD].
     */
    @get:StyleRes
    val accentOverlayResourceId: Int

    /**
     * Returns the overlay with the colors of [colorTheme], or `null` if there are none to apply on top of the app
     * theme.
     */
    @StyleRes
    fun getColorOverlayResourceId(colorTheme: ColorTheme, theme: Theme): Int?

    /**
     * Returns the overlay for [cornerStyle], or `null` if the app theme already uses it.
     */
    @StyleRes
    fun getCornerOverlayResourceId(cornerStyle: CornerStyle): Int?

    /**
     * Returns the overlay for [font], or `null` if the app theme already uses it.
     */
    @StyleRes
    fun getFontOverlayResourceId(font: AppFont): Int?
}
