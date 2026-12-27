package net.thunderbird.feature.mail.message.reader.impl.css

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEmpty
import kotlin.test.Test
import net.thunderbird.core.common.mail.html.HtmlColors
import net.thunderbird.core.common.mail.html.HtmlSettings
import net.thunderbird.feature.mail.message.reader.impl.css.factory.LegacyGlobalCssStyleProviderFactory

class LegacyGlobalCssStyleProviderTest {
    private val testSubject = LegacyGlobalCssStyleProviderFactory()
    private val colors = HtmlColors(background = "#101510", text = "#dfe4dc", link = "#8cd69a")

    @Test
    fun `should use the colors of the theme in dark mode`() {
        val style = testSubject.create(createHtmlSettings(useDarkMode = true, colors)).style

        assertThat(style).contains("background: #101510 !important")
        assertThat(style).contains("color: #dfe4dc !important")
        assertThat(style).contains(":link, :link * { color: #8cd69a !important }")
    }

    @Test
    fun `should use the default colors in dark mode when the theme has none`() {
        val style = testSubject.create(createHtmlSettings(useDarkMode = true, colors = null)).style

        assertThat(style).contains("background: #121212 !important")
    }

    @Test
    fun `should not change colors in light mode`() {
        val style = testSubject.create(createHtmlSettings(useDarkMode = false, colors)).style

        assertThat(style).isEmpty()
    }

    private fun createHtmlSettings(useDarkMode: Boolean, colors: HtmlColors?) = HtmlSettings(
        useDarkMode = useDarkMode,
        useFixedWidthFont = false,
        darkModeColors = colors,
    )
}
