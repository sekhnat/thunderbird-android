package net.thunderbird.core.ui.theme.api

import net.thunderbird.core.common.mail.html.HtmlColors

private const val HEX_RADIX = 16
private const val HEX_LENGTH = 6
private const val RGB_MASK = 0xFFFFFF

fun ThemeColors.toHtmlColors() = HtmlColors(
    background = surface.toCssColor(),
    text = onSurface.toCssColor(),
    link = primary.toCssColor(),
)

private fun Int.toCssColor(): String = "#" + (this and RGB_MASK).toString(HEX_RADIX).padStart(HEX_LENGTH, '0')
