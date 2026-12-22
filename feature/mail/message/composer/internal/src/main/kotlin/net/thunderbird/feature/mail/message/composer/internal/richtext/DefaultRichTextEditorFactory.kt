package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.view.ViewGroup
import android.widget.EditText
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditor
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditorFactory
import net.thunderbird.feature.mail.message.composer.richtext.RichTextHtmlConverter

internal class DefaultRichTextEditorFactory(
    private val converter: RichTextHtmlConverter,
    private val themeProvider: FeatureThemeProvider,
) : RichTextEditorFactory {
    override fun create(
        editText: EditText,
        toolbarContainer: ViewGroup,
        isDarkTheme: Boolean,
        onFormattingChanged: Runnable,
    ): RichTextEditor {
        val editor = DefaultRichTextEditor(editText, toolbarContainer, converter, onFormattingChanged)
        val toolbar = ComposeView(toolbarContainer.context).apply {
            setContent {
                val state by editor.toolbarState.collectAsState()
                themeProvider.WithTheme(darkTheme = isDarkTheme) {
                    RichTextToolbar(
                        state = state,
                        onStyleClick = editor::toggleStyle,
                        onBlockStyleClick = editor::toggleBlockStyle,
                        onLinkChange = editor::setLink,
                        onClearFormattingClick = editor::clearFormatting,
                    )
                }
            }
        }
        toolbarContainer.addView(toolbar)
        return editor
    }
}
