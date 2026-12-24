package net.thunderbird.feature.mail.message.composer.internal.richtext

private const val RGB_MASK = 0xFFFFFF
private const val OPAQUE = 0xFF shl 24
private const val HEX_RADIX = 16
private const val MAX_COMPONENT = 255
private const val COMPONENT_BITS = 8
private const val RED_SHIFT = 16
private const val RED_WEIGHT = 299
private const val GREEN_WEIGHT = 587
private const val BLUE_WEIGHT = 114
private const val DARK_THRESHOLD = 128_000

private val HEX_COLOR_REGEX = Regex("#([0-9a-f]{3}|[0-9a-f]{6})")
private val RGB_COLOR_REGEX = Regex("""rgba?\(\s*(\d+)[\s,]+(\d+)[\s,]+(\d+)(?:[\s,/]+([\d.]+)%?)?\s*\)""")
private val COLOR_REGEX = Regex("""#[0-9a-f]+|rgba?\([^)]*\)|[a-z]+""")

@Suppress("MagicNumber")
private val NAMED_COLORS = mapOf(
    "black" to 0x000000,
    "silver" to 0xC0C0C0,
    "gray" to 0x808080,
    "grey" to 0x808080,
    "white" to 0xFFFFFF,
    "maroon" to 0x800000,
    "red" to 0xFF0000,
    "purple" to 0x800080,
    "fuchsia" to 0xFF00FF,
    "magenta" to 0xFF00FF,
    "green" to 0x008000,
    "lime" to 0x00FF00,
    "olive" to 0x808000,
    "yellow" to 0xFFFF00,
    "navy" to 0x000080,
    "blue" to 0x0000FF,
    "teal" to 0x008080,
    "aqua" to 0x00FFFF,
    "cyan" to 0x00FFFF,
    "orange" to 0xFFA500,
)

/**
 * An opaque color of a table cell.
 */
@JvmInline
internal value class CellColor private constructor(private val rgb: Int) {
    val argb: Int get() = rgb or OPAQUE

    val css: String get() = "#" + rgb.toString(HEX_RADIX).padStart(length = 6, '0')

    /** Black or white, whichever is easier to read on this color. */
    val contrastingColor: CellColor get() = if (isDark) WHITE else BLACK

    private val isDark: Boolean
        get() {
            val red = rgb shr RED_SHIFT
            val green = (rgb shr COMPONENT_BITS) and MAX_COMPONENT
            val blue = rgb and MAX_COMPONENT
            return red * RED_WEIGHT + green * GREEN_WEIGHT + blue * BLUE_WEIGHT < DARK_THRESHOLD
        }

    companion object {
        val BLACK = CellColor(0)
        val WHITE = CellColor(RGB_MASK)

        /**
         * Finds the first color in a CSS value, e.g. of the `background` property.
         *
         * @return `null` if there is no color, or it is transparent.
         */
        fun parse(css: String): CellColor? = COLOR_REGEX.findAll(css.lowercase()).firstNotNullOfOrNull { match ->
            val color = match.value
            NAMED_COLORS[color]?.let { CellColor(it) } ?: parseHex(color) ?: parseRgb(color)
        }

        private fun parseHex(color: String): CellColor? {
            val digits = HEX_COLOR_REGEX.matchEntire(color)?.groupValues?.get(1) ?: return null
            val allDigits = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
            return CellColor(allDigits.toInt(HEX_RADIX))
        }

        private fun parseRgb(color: String): CellColor? {
            val values = RGB_COLOR_REGEX.matchEntire(color)?.groupValues?.drop(1) ?: return null
            val isTransparent = values.last().toFloatOrNull() == 0f
            val rgb = values.dropLast(1).fold(0) { rgb, component ->
                (rgb shl COMPONENT_BITS) or (component.toIntOrNull() ?: MAX_COMPONENT).coerceAtMost(MAX_COMPONENT)
            }
            return CellColor(rgb).takeUnless { isTransparent }
        }
    }
}
