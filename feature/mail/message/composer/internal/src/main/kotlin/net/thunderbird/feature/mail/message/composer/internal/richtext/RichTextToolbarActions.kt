package net.thunderbird.feature.mail.message.composer.internal.richtext

/**
 * What the user can do using the toolbar. It applies to the selected text, or the text typed next.
 */
internal interface RichTextToolbarActions {
    fun toggleStyle(style: InlineStyle)
    fun toggleBlockStyle(style: BlockStyle)

    /**
     * @param value `null` to use the default.
     */
    fun setAttribute(attribute: TextAttribute, value: String?)
    fun setAlignment(alignment: TextAlignment)

    /**
     * @param url `null` to remove the link.
     */
    fun setLink(url: String?)
    fun clearFormatting()
    fun addPictures(source: PictureSource)
    fun insertTable(rowCount: Int, columnCount: Int)
}
