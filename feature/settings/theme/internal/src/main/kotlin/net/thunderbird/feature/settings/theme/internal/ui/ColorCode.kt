package net.thunderbird.feature.settings.theme.internal.ui

private const val HEX_RADIX = 16
private const val OPAQUE = 0xFF000000.toInt()
private const val RGB_MASK = 0xFFFFFF
private val COLOR_CODE = Regex("#?([0-9a-fA-F]{6})")

/**
 * Returns the opaque color for a code like `#1373D9`, or `null` if it isn't valid.
 */
internal fun parseColorCode(colorCode: String): Int? {
    val digits = COLOR_CODE.matchEntire(colorCode.trim())?.groupValues?.get(1) ?: return null
    return digits.toInt(HEX_RADIX) or OPAQUE
}

internal fun formatColorCode(color: Int): String = "#%06X".format(color and RGB_MASK)
