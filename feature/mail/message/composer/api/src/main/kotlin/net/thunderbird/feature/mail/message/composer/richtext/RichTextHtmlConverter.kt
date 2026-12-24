package net.thunderbird.feature.mail.message.composer.richtext

import android.text.Spanned

/**
 * Converts between the styled text the user edits and the HTML that is put into messages and signatures.
 *
 * Supported are bold, italic, underlined and struck through text, fonts, sizes, colors, links, alignment, bulleted and
 * numbered lists, quotes, tables, and pictures that are part of the message.
 */
interface RichTextHtmlConverter {
    /**
     * Converts [text] to an HTML fragment that only contains supported formatting and safe links.
     *
     * @param defaultStyle Used for text without its own font or size.
     */
    fun toHtml(text: CharSequence, defaultStyle: DefaultTextStyle = DefaultTextStyle.NONE): String

    /**
     * Converts [text] to plain text, using markers for list items, quotes and link targets.
     */
    fun toPlainText(text: CharSequence): String

    /**
     * Converts an HTML fragment to styled text. Formatting that isn't supported is dropped.
     *
     * @param defaultStyle Text that uses this font or size is not formatted.
     */
    fun fromHtml(html: String, defaultStyle: DefaultTextStyle = DefaultTextStyle.NONE): Spanned

    fun hasFormatting(text: CharSequence): Boolean

    /**
     * Whether [html] can be edited as styled text without losing any of its formatting. Tables can't be edited.
     */
    fun isFullySupported(html: String): Boolean
}
