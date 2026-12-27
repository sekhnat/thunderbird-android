package net.thunderbird.core.ui.theme.api

/**
 * Colors of the chosen theme for content that can't use the theme of an activity, e.g. widgets and message bodies.
 */
data class ThemeColors(
    val primary: Int,
    val onPrimary: Int,
    val surface: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val surfaceContainerHigh: Int,
    val outlineVariant: Int,
)
