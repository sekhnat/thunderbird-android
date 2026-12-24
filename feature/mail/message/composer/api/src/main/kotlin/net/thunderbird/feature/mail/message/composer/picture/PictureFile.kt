package net.thunderbird.feature.mail.message.composer.picture

import java.io.File

/**
 * A picture without location or other hidden data.
 *
 * @property width The width in pixels.
 * @property height The height in pixels.
 */
data class PictureFile(
    val file: File,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val isAnimated: Boolean = false,
) {
    /** The usual ending of the file name. */
    val extension: String get() = mimeType.substringAfter('/').replace("jpeg", "jpg")

    /**
     * The sizes that make the picture smaller, and its original size. An animation can't be resized.
     */
    val availableSizes: List<PictureSize>
        get() = PictureSize.entries.filter { it.width == null || (!isAnimated && it.width < width) }
}
