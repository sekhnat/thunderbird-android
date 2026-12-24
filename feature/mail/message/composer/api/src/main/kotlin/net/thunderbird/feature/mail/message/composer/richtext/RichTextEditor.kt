package net.thunderbird.feature.mail.message.composer.richtext

import android.view.ViewGroup
import android.widget.EditText

/**
 * Adds rich text editing to an [EditText].
 */
interface RichTextEditor {
    /**
     * Whether text can be formatted. When `false`, the toolbar is hidden. Existing formatting is kept.
     */
    var isFormattingEnabled: Boolean

    /**
     * Whether tables can be pasted into the text. They are displayed as preview and can't be edited.
     */
    var isTableSupportEnabled: Boolean

    /**
     * The font and size of text without its own ones. If it is set, all text counts as formatted while
     * [isFormattingEnabled] is `true`.
     */
    var defaultTextStyle: DefaultTextStyle

    val hasFormatting: Boolean

    /**
     * The content as an HTML fragment.
     */
    val html: String

    /**
     * The content as plain text, with markers in place of lists, quotes and link targets.
     */
    val plainText: String

    fun setHtml(html: String)
}

fun interface RichTextEditorFactory {
    /**
     * @param editText The view containing the text to format.
     * @param toolbarContainer An empty view the formatting toolbar is added to.
     * @param isDarkTheme Whether to use the dark theme for the toolbar.
     * @param onFormattingChanged Called when the user changed the formatting of the text.
     */
    fun create(
        editText: EditText,
        toolbarContainer: ViewGroup,
        isDarkTheme: Boolean,
        onFormattingChanged: Runnable,
    ): RichTextEditor
}
