package net.thunderbird.feature.mail.message.composer.internal.html

import assertk.assertThat
import assertk.assertions.isEqualTo
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeColors
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider
import net.thunderbird.core.ui.theme.api.ThemeManager
import org.junit.Test

class DefaultMessageComposerHtmlSettingsProviderTest {

    @Test
    fun `create should enable dark mode when compose theme is dark`() {
        // Arrange
        val testSubject = DefaultMessageComposerHtmlSettingsProvider(
            themeManager = FakeThemeManager(messageComposeTheme = Theme.DARK),
            themeColorsProvider = FakeThemeColorsProvider(),
        )

        // Act
        val result = testSubject.create()

        // Assert
        assertThat(result.useDarkMode).isEqualTo(true)
        assertThat(result.useFixedWidthFont).isEqualTo(false)
    }

    @Test
    fun `create should disable dark mode when compose theme is light`() {
        // Arrange
        val testSubject = DefaultMessageComposerHtmlSettingsProvider(
            themeManager = FakeThemeManager(messageComposeTheme = Theme.LIGHT),
            themeColorsProvider = FakeThemeColorsProvider(),
        )

        // Act
        val result = testSubject.create()

        // Assert
        assertThat(result.useDarkMode).isEqualTo(false)
        assertThat(result.useFixedWidthFont).isEqualTo(false)
    }
}

private class FakeThemeManager(
    override val messageComposeTheme: Theme,
) : ThemeManager {
    override val appTheme: Theme = Theme.LIGHT
    override val messageViewTheme: Theme = Theme.LIGHT
}

private class FakeThemeColorsProvider : ThemeColorsProvider {
    override fun isAvailable(colorTheme: ColorTheme): Boolean = true
    override fun getColors(theme: Theme): ThemeColors? = null
    override fun getPreviewColors(appearance: ThemeAppearance, theme: Theme): ThemeColors = error("not implemented")
}
