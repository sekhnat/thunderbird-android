package net.thunderbird.core.ui.theme.api

import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance

interface ThemeColorsProvider {
    /**
     * Whether this device supports [colorTheme].
     */
    fun isAvailable(colorTheme: ColorTheme): Boolean

    /**
     * Returns the colors of the chosen theme, or `null` if the default colors are used.
     */
    fun getColors(theme: Theme): ThemeColors?

    /**
     * Returns the colors that would be used with [appearance].
     */
    fun getPreviewColors(appearance: ThemeAppearance, theme: Theme): ThemeColors
}
