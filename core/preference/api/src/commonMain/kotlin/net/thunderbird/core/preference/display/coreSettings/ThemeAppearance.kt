package net.thunderbird.core.preference.display.coreSettings

val DISPLAY_SETTINGS_DEFAULT_COLOR_THEME = ColorTheme.THUNDERBIRD
const val DISPLAY_SETTINGS_DEFAULT_CUSTOM_THEME_COLOR = 0xFF1373D9.toInt()
val DISPLAY_SETTINGS_DEFAULT_CORNER_STYLE = CornerStyle.STANDARD
val DISPLAY_SETTINGS_DEFAULT_APP_FONT = AppFont.SYSTEM

/**
 * The look of the app. Whether the light or dark version is used is a separate setting.
 *
 * @property customColor The color that the palette of [ColorTheme.CUSTOM] is built from.
 */
data class ThemeAppearance(
    val colorTheme: ColorTheme = DISPLAY_SETTINGS_DEFAULT_COLOR_THEME,
    val customColor: Int = DISPLAY_SETTINGS_DEFAULT_CUSTOM_THEME_COLOR,
    val cornerStyle: CornerStyle = DISPLAY_SETTINGS_DEFAULT_CORNER_STYLE,
    val font: AppFont = DISPLAY_SETTINGS_DEFAULT_APP_FONT,
)

/**
 * The names are stored and exported, so they can't be changed.
 */
enum class ColorTheme {
    THUNDERBIRD,
    BLACK,
    FOREST,
    PLUM,
    SEPIA,
    HIGH_CONTRAST,

    /**
     * Uses the colors that the system derives from the wallpaper.
     */
    WALLPAPER,

    /**
     * Uses a palette that is built from a color chosen by the user.
     */
    CUSTOM,
}

/**
 * The names are stored and exported, so they can't be changed.
 */
enum class CornerStyle {
    SQUARE,
    STANDARD,
    ROUND,
}

/**
 * The names are stored and exported, so they can't be changed.
 */
enum class AppFont {
    SYSTEM,
    SERIF,
    MONOSPACE,
}
