package net.thunderbird.feature.mail.message.composer.picture

/**
 * The size of a picture in the text of a message.
 *
 * @property width The width in pixels, or `null` to keep the size of the picture.
 */
enum class PictureSize(val width: Int?) {
    SMALL(width = 320),
    MEDIUM(width = 640),
    LARGE(width = 1024),
    ORIGINAL(width = null),
}
