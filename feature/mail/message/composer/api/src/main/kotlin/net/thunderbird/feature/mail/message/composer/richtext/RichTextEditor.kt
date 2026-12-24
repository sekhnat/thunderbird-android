package net.thunderbird.feature.mail.message.composer.richtext

import android.view.ViewGroup
import android.widget.EditText
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture
import net.thunderbird.feature.mail.message.composer.picture.PictureSupport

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

    /**
     * Provides the pictures in the text. Without it, there can't be any.
     */
    var pictureSupport: PictureSupport?

    /**
     * The content IDs of the pictures, in the order of the text.
     */
    val pictureIds: List<String>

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

    /**
     * Replaces the selected text with [pictures].
     */
    fun insertPictures(pictures: List<InlinePicture>)

    /**
     * @param index The position in [pictureIds].
     */
    fun replacePicture(index: Int, picture: InlinePicture)

    /**
     * Has to be called when files of pictures have been loaded.
     */
    fun onPictureFilesChanged()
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
