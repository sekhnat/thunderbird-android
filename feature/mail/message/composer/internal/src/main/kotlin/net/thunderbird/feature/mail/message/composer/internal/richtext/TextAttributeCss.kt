package net.thunderbird.feature.mail.message.composer.internal.richtext

import kotlin.math.roundToInt
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont

private const val POINTS_PER_PIXEL = 0.75f

/** The sizes of the `<font>` element, starting with 1. */
@Suppress("MagicNumber")
private val HTML_FONT_SIZES = listOf(8, 10, 12, 14, 18, 24, 36)

/**
 * Writes the attributes as CSS.
 *
 * Highlighted text always gets a color, because the default one can't be read on it in a dark theme.
 */
internal fun Map<TextAttribute, String>.toCss(): String {
    val highlight = get(TextAttribute.HIGHLIGHT)?.let { RgbColor.parse(it) }
    val color = get(TextAttribute.COLOR) ?: highlight?.contrastingColor?.css
    return listOfNotNull(
        get(TextAttribute.FONT)?.let { fontOf(it) }?.let { "font-family:${it.css}" },
        get(TextAttribute.SIZE)?.let { "font-size:${it}pt" },
        color?.let { "color:$it" },
        highlight?.let { "background-color:${it.css}" },
    ).joinToString(separator = ";")
}

/**
 * Adds the attributes that are set by CSS properties or the attributes of the `<font>` element.
 *
 * @param isInline Whether the element only contains text. The background of other elements is not a highlight.
 */
internal fun Map<TextAttribute, String>.withCss(
    css: Map<String, String>,
    isInline: Boolean,
): Map<TextAttribute, String> {
    val attributes = toMutableMap()
    css["font-family"]?.let { families -> findFont(families)?.let { attributes[TextAttribute.FONT] = it.name } }
    css["font-size"]?.let { size -> parseFontSize(size)?.let { attributes[TextAttribute.SIZE] = it.toString() } }
    css["color"]?.let { color -> RgbColor.parse(color)?.let { attributes[TextAttribute.COLOR] = it.css } }
    val background = (css["background-color"] ?: css["background"]).takeIf { isInline }
    background?.let { color -> RgbColor.parse(color)?.let { attributes[TextAttribute.HIGHLIGHT] = it.css } }
    return attributes
}

/**
 * Converts the attributes of the `<font>` element to CSS properties.
 */
internal fun fontElementCss(face: String, size: String, color: String): Map<String, String> = buildMap {
    if (face.isNotBlank()) put("font-family", face.lowercase())
    size.trim().toIntOrNull()?.let { HTML_FONT_SIZES.getOrNull(it - 1) }?.let { put("font-size", "${it}pt") }
    if (color.isNotBlank()) put("color", color)
}

/**
 * Drops everything that looks like the default, because a fixed color can't be read in every theme.
 */
internal fun Map<TextAttribute, String>.withoutDefaults(
    defaultAttributes: Map<TextAttribute, String>,
): Map<TextAttribute, String> {
    val highlight = get(TextAttribute.HIGHLIGHT)?.let { RgbColor.parse(it) }?.takeIf { it != RgbColor.WHITE }
    return filter { (attribute, value) ->
        when (attribute) {
            TextAttribute.FONT, TextAttribute.SIZE -> defaultAttributes[attribute] != value
            TextAttribute.COLOR -> value != (highlight?.contrastingColor ?: RgbColor.WHITE).css && value != BLACK_CSS
            TextAttribute.HIGHLIGHT -> highlight != null
        }
    }
}

private val BLACK_CSS = RgbColor.BLACK.css

private fun findFont(families: String): TextFont? {
    return families.split(',').map { it.trim().trim('"', '\'') }.firstNotNullOfOrNull { family ->
        TextFont.entries.firstOrNull { it.displayName.equals(family, ignoreCase = true) }
    }
}

private fun parseFontSize(size: String): Int? {
    val points = when {
        size.endsWith("pt") -> size.removeSuffix("pt").trim().toFloatOrNull()
        size.endsWith("px") -> size.removeSuffix("px").trim().toFloatOrNull()?.times(POINTS_PER_PIXEL)
        else -> null
    }
    return points?.takeIf { it > 0 && it.isFinite() }?.roundToInt()
        ?.coerceIn(DefaultTextStyle.SIZES.first(), DefaultTextStyle.SIZES.last())
}
