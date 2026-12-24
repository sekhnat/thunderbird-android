package net.thunderbird.core.file

private const val MAX_NAME_BYTES = 200
private const val MAX_EXTENSION_BYTES = 20
private const val REPLACEMENT = '_'
private const val RESERVED_CHARACTERS = "/\\:*?\"<>|"

/** Characters that change the direction of text. They can hide the real extension of a file. */
private val DIRECTION_CHARACTERS = listOf('\u061C', '\u200E', '\u200F') + ('\u202A'..'\u202E') + ('\u2066'..'\u2069')

/**
 * Turns a name from an untrusted source into the name of a file: without a path, invisible characters, and short enough
 * to add a number to it.
 *
 * @return The name, or an empty string if nothing is left of it.
 */
internal fun sanitizeFileName(name: String): String {
    val cleanName = name
        .filterNot { it.isISOControl() || it in DIRECTION_CHARACTERS }
        .map { if (it in RESERVED_CHARACTERS) REPLACEMENT else it }
        .joinToString("")
        .trim()
        .trimEnd('.', ' ')
    // A leading dot would hide the file
    val visibleName = if (cleanName.startsWith('.')) REPLACEMENT + cleanName.drop(1) else cleanName

    if (visibleName.utf8Size() <= MAX_NAME_BYTES) return visibleName

    val extension = visibleName.substringAfterLast('.', missingDelimiterValue = "")
        .let { if (it.isEmpty() || it.utf8Size() > MAX_EXTENSION_BYTES) "" else ".$it" }
    return visibleName.removeSuffix(extension).takeUtf8Bytes(MAX_NAME_BYTES - extension.utf8Size()) + extension
}

private fun String.utf8Size() = encodeToByteArray().size

private fun String.takeUtf8Bytes(limit: Int): String {
    var length = minOf(length, limit)
    while (substring(0, length).utf8Size() > limit) length--
    if (length > 0 && this[length - 1].isHighSurrogate()) length--
    return substring(0, length)
}
