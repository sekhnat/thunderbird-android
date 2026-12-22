package net.thunderbird.feature.mail.message.composer.internal.richtext

/**
 * The formatting at the cursor or of the selected text.
 */
internal data class RichTextToolbarState(
    val styles: Set<InlineStyle> = emptySet(),
    val blockStyle: BlockStyle? = null,
    val linkUrl: String? = null,
)
