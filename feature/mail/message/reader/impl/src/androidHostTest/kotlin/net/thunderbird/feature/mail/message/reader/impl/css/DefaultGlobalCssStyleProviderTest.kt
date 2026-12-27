package net.thunderbird.feature.mail.message.reader.impl.css

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.doesNotContain
import kotlin.test.Test
import net.thunderbird.core.common.mail.html.HtmlColors
import net.thunderbird.core.common.mail.html.HtmlSettings
import net.thunderbird.feature.mail.message.reader.api.css.CssClassNameProvider
import net.thunderbird.feature.mail.message.reader.api.css.CssVariableNameProvider
import net.thunderbird.feature.mail.message.reader.impl.css.factory.DefaultGlobalCssStyleProviderFactory

class DefaultGlobalCssStyleProviderTest {

    @Test
    fun `style should set main content box sizing to border box`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        val style = testSubject.create(createHtmlSettings()).style

        // Assert
        assertThat(style).contains("box-sizing: border-box")
    }

    @Test
    fun `style should preserve main content width and padding`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        val style = testSubject.create(createHtmlSettings()).style
        val mainContentRule = style.mainContentRule()

        // Assert
        assertThat(mainContentRule).contains("width: 100%")
        assertThat(mainContentRule).contains("padding: 0 8px")
    }

    @Test
    fun `style should preserve pre wrapping`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        val style = testSubject.create(createHtmlSettings()).style

        // Assert
        assertThat(style).contains("white-space: pre-wrap")
    }

    @Test
    fun `style should use the colors of the theme in dark mode only`() {
        // Arrange
        val testSubject = createTestSubject()
        val settings = createHtmlSettings().copy(
            darkModeColors = HtmlColors(background = "#101510", text = "#dfe4dc", link = "#8cd69a"),
        )

        // Act
        val darkStyle = testSubject.create(settings.copy(useDarkMode = true)).style
        val lightStyle = testSubject.create(settings).style

        // Assert
        assertThat(darkStyle).contains("body { background-color: #101510; color: #dfe4dc; }")
        assertThat(darkStyle).contains("a:link { color: #8cd69a; }")
        assertThat(lightStyle).doesNotContain("#101510")
    }

    private fun createTestSubject(): DefaultGlobalCssStyleProviderFactory {
        return DefaultGlobalCssStyleProviderFactory(
            cssClassNameProvider = FakeCssClassNameProvider,
            cssVariableNameProvider = FakeCssVariableNameProvider,
        )
    }

    private fun createHtmlSettings(): HtmlSettings {
        return HtmlSettings(
            useDarkMode = false,
            useFixedWidthFont = false,
        )
    }

    private fun String.mainContentRule(): String {
        return substringAfter("  .root.main-content {")
            .substringBefore("  .root.main-content pre {")
    }

    private object FakeCssClassNameProvider : CssClassNameProvider {
        override val defaultNamespaceClassName = "default-namespace"
        override val rootClassName = "root"
        override val mainContentClassName = "main-content"
        override val plainTextMessagePreClassName = "plain-text-message-pre"
        override val signatureClassName = "signature"
    }

    private object FakeCssVariableNameProvider : CssVariableNameProvider {
        override val blockquoteDefaultBorderLeftColor = "--blockquote-default-border-left-color"
    }
}
