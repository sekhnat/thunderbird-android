package net.thunderbird.feature.mail.message.reader.impl.css

import net.thunderbird.core.common.mail.html.HtmlColors
import net.thunderbird.feature.mail.message.reader.api.css.CssClassNameProvider
import net.thunderbird.feature.mail.message.reader.api.css.CssVariableNameProvider
import net.thunderbird.feature.mail.message.reader.api.css.GlobalCssStyleProvider
import org.intellij.lang.annotations.Language

internal val DEFAULT_DARK_MODE_COLORS = HtmlColors(
    background = "#121212",
    text = "#F3F3F3",
    link = "#CCFF33",
)

internal class DefaultGlobalCssStyleProvider(
    cssClassNameProvider: CssClassNameProvider,
    cssVariableNameProvider: CssVariableNameProvider,
    darkModeColors: HtmlColors? = null,
) : GlobalCssStyleProvider {
    // Only sets defaults, so colors chosen by the sender are still used
    private val darkModeStyle: String = if (darkModeColors != null) {
        """
        |  body { background-color: ${darkModeColors.background}; color: ${darkModeColors.text}; }
        |  a:link { color: ${darkModeColors.link}; }
        """.trimMargin()
    } else {
        ""
    }

    @Language("HTML")
    override val style: String = """
        |<style>
        |  body { font-size: 0.9rem; }
        |$darkModeStyle
        |  .clear:after {
        |    content: "";
        |    clear: both;
        |    display: block;
        |  }
        |  .${cssClassNameProvider.rootClassName} {
        |    display: block;
        |    user-select: auto;
        |    -webkit-user-select: auto;
        |  }
        |  .${cssClassNameProvider.rootClassName}.${cssClassNameProvider.mainContentClassName} {
        |    box-sizing: border-box;
        |    width: 100%;
        |    overflow-wrap: break-word;
        |    padding: 0 8px;
        |  }
        |  .${cssClassNameProvider.rootClassName}.${cssClassNameProvider.mainContentClassName} pre {
        |    white-space: pre-wrap;
        |  }
        |  .${cssClassNameProvider.rootClassName}.${cssClassNameProvider.mainContentClassName} blockquote {
        |    margin: auto 0 auto 0.8ex !important;
        |    padding-left: 1ex !important;
        |    border-left-width: 1px !important;
        |    border-left-style: solid !important;
        |    border-left-color: var(${cssVariableNameProvider.blockquoteDefaultBorderLeftColor}, #ccc);
        |  }
        |</style>
    """.trimMargin()
}

// TODO(#10498): Remove when UseNewMessageReaderCssStyles is no longer required
internal class LegacyGlobalCssStyleProvider(
    useDarkMode: Boolean,
    darkModeColors: HtmlColors,
) : GlobalCssStyleProvider {
    @Language("HTML")
    override val style: String = if (useDarkMode) {
        """
        |<style type="text/css">
        |  * {
        |    background: ${darkModeColors.background} !important;
        |    color: ${darkModeColors.text} !important
        |  }
        |  :link, :link * { color: ${darkModeColors.link} !important }
        |  :visited, :visited * { color: #551A8B !important }
        |</style>
        """.trimMargin()
    } else {
        ""
    }
}
