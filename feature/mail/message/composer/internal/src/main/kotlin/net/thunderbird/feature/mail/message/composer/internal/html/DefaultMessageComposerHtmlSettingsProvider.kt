package net.thunderbird.feature.mail.message.composer.internal.html

import net.thunderbird.core.common.mail.html.HtmlSettings
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider
import net.thunderbird.core.ui.theme.api.ThemeManager
import net.thunderbird.core.ui.theme.api.toHtmlColors
import net.thunderbird.feature.mail.message.composer.html.MessageComposerHtmlSettingsProvider

internal class DefaultMessageComposerHtmlSettingsProvider(
    private val themeManager: ThemeManager,
    private val themeColorsProvider: ThemeColorsProvider,
) : MessageComposerHtmlSettingsProvider {
    override fun create(): HtmlSettings = HtmlSettings(
        useDarkMode = themeManager.messageComposeTheme == Theme.DARK,
        useFixedWidthFont = false,
        darkModeColors = themeColorsProvider.getColors(Theme.DARK)?.toHtmlColors(),
    )
}
