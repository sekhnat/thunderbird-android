package net.thunderbird.feature.mail.message.composer.internal.richtext

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The formatting at the cursor or of the selected text.
 *
 * @property attributes Includes the default font and size. Attributes that are not the same for the whole selection are
 *   missing.
 * @property alignment `null` if it is not the same for all selected lines.
 */
internal data class RichTextToolbarState(
    val styles: Set<InlineStyle> = emptySet(),
    val attributes: Map<TextAttribute, String> = emptyMap(),
    val alignment: TextAlignment? = TextAlignment.LEFT,
    val blockStyle: BlockStyle? = null,
    val linkUrl: String? = null,
    val pictureSources: ImmutableList<PictureSource> = persistentListOf(),
    val isTableSupported: Boolean = false,
)

internal enum class PictureSource {
    GALLERY,
    CAMERA,
}
