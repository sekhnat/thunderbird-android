package net.thunderbird.feature.mail.message.composer.richtext

/**
 * The font and size of text without its own formatting.
 *
 * @property font `null` to leave it to the app that displays the message.
 * @property size The size in points, or `null` to leave it to the app that displays the message.
 */
data class DefaultTextStyle(
    val font: TextFont? = null,
    val size: Int? = null,
) {
    val isSet: Boolean get() = font != null || size != null

    companion object {
        @JvmField
        val NONE = DefaultTextStyle()

        /** The font sizes to choose from, in points. */
        @Suppress("MagicNumber")
        val SIZES: List<Int> = listOf(8, 9, 10, 11, 12, 14, 16, 18, 20, 24, 28, 36)
    }
}
