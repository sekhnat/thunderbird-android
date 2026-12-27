package net.thunderbird.core.common.mail.html

/**
 * @property darkModeColors The colors to use in dark mode, or `null` to use the default ones.
 */
data class HtmlSettings(
    val useDarkMode: Boolean,
    val useFixedWidthFont: Boolean,
    val darkModeColors: HtmlColors? = null,
)

/**
 * Colors in the format used by CSS, e.g. `#121212`.
 */
data class HtmlColors(
    val background: String,
    val text: String,
    val link: String,
)
