package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.SpannableStringBuilder
import android.text.Spanned
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture

/**
 * Like a table, a picture is a single character with an annotation. It can be inside of a line.
 */
private const val PICTURE_ANNOTATION_KEY = "net.thunderbird.richtext.picture"
private const val SEPARATOR = ' '
private const val PICTURE_CSS = "max-width:100%;height:auto"
private const val CONTENT_ID_SCHEME = "cid:"
private const val MAX_SIZE = 20_000

private val CONTENT_ID_REGEX = Regex("""[^\s<>"'\\]{1,250}""")

internal fun SpannableStringBuilder.appendPicture(picture: InlinePicture) {
    val value = listOf(picture.contentId, picture.width ?: "", picture.height ?: "").joinToString("$SEPARATOR")
    append(OBJECT_CHARACTER.toString(), Annotation(PICTURE_ANNOTATION_KEY, value), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

internal val Annotation.isPicture: Boolean get() = key == PICTURE_ANNOTATION_KEY

internal fun Annotation.toPicture(): InlinePicture? {
    val parts = value.split(SEPARATOR)
    return parts.first().takeIf { CONTENT_ID_REGEX.matches(it) }
        ?.let { InlinePicture(it, width = parts.getOrNull(1).toSize(), height = parts.getOrNull(2).toSize()) }
}

/**
 * The annotations of all pictures, in the order of the text.
 */
internal fun Spanned.pictureAnnotations(start: Int = 0, end: Int = length): List<Annotation> {
    return objectAnnotations(start, end).filter { it.isPicture }
}

internal fun Spanned.pictureAt(position: Int): InlinePicture? {
    return pictureAnnotations(position, position + 1).firstOrNull()?.toPicture()
}

internal fun InlinePicture.toHtml(): String {
    val size = listOfNotNull(width?.let { """ width="$it"""" }, height?.let { """ height="$it"""" }).joinToString("")
    val source = CONTENT_ID_SCHEME + contentId.replace("&", "&amp;")
    return """<img src="$source"$size style="$PICTURE_CSS" alt="">"""
}

/**
 * @return `null` if the picture isn't a part of the message. It isn't loaded from the internet, because that would tell
 *   its owner about the message.
 */
internal fun readPicture(source: String, width: String, height: String): InlinePicture? {
    if (!source.startsWith(CONTENT_ID_SCHEME, ignoreCase = true)) return null

    val contentId = source.drop(CONTENT_ID_SCHEME.length)
    return contentId.takeIf { CONTENT_ID_REGEX.matches(it) }?.let { InlinePicture(it, width.toSize(), height.toSize()) }
}

private fun String?.toSize(): Int? = orEmpty().trim().removeSuffix("px").toIntOrNull()?.takeIf { it in 1..MAX_SIZE }
