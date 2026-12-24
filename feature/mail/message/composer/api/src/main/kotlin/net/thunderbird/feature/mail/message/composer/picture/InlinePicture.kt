package net.thunderbird.feature.mail.message.composer.picture

import kotlin.math.roundToInt

/** Some apps display a picture in exactly this size, even if it is wider than the screen. */
private const val MAX_DISPLAY_WIDTH = 1024

/**
 * A picture in the text of a message.
 *
 * @property contentId Identifies the file of the picture in the message.
 * @property width The width in which the picture is displayed, or `null` to use the one of the file.
 * @property height The height in which the picture is displayed, or `null` to use the one of the file.
 */
data class InlinePicture(
    val contentId: String,
    val width: Int? = null,
    val height: Int? = null,
) {
    companion object {
        fun of(contentId: String, file: PictureFile): InlinePicture {
            val width = minOf(file.width, MAX_DISPLAY_WIDTH)
            val height = (file.height.toFloat() * width / file.width).roundToInt().coerceAtLeast(1)
            return InlinePicture(contentId, width, height)
        }
    }
}
