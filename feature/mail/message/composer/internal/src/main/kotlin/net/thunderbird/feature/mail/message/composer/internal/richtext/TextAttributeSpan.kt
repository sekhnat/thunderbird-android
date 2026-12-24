package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.Spannable
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.text.style.TypefaceSpan

/** Highlights are applied first, because the color they use for the text can be replaced by another one. */
private const val HIGHLIGHT_PRIORITY = 1 shl Spanned.SPAN_PRIORITY_SHIFT

/**
 * Displays the attribute of an annotation.
 *
 * @param defaultSize The font size of the text without attributes, in points.
 */
internal class TextAttributeSpan(
    val annotation: Annotation,
    val attribute: TextAttribute,
    val defaultSize: Int,
) : MetricAffectingSpan() {
    private val value = annotation.value
    private val color = RgbColor.parse(value)
    private val sizeFactor = (value.toIntOrNull() ?: defaultSize).toFloat() / defaultSize
    private val typefaceSpan = fontOf(value)?.let { TypefaceSpan(it.fontFamily) }

    override fun updateMeasureState(textPaint: TextPaint) {
        when (attribute) {
            TextAttribute.FONT -> typefaceSpan?.updateMeasureState(textPaint)
            TextAttribute.SIZE -> textPaint.textSize *= sizeFactor
            TextAttribute.COLOR, TextAttribute.HIGHLIGHT -> Unit
        }
    }

    override fun updateDrawState(textPaint: TextPaint) {
        updateMeasureState(textPaint)
        if (color == null) return

        if (attribute == TextAttribute.COLOR) textPaint.color = color.argb
        if (attribute == TextAttribute.HIGHLIGHT) {
            textPaint.bgColor = color.argb
            textPaint.color = color.contrastingColor.argb
        }
    }
}

/**
 * Makes sure there is exactly one [TextAttributeSpan] for each attribute.
 */
internal fun Spannable.displayAttributes(defaultSize: Int = NORMAL_FONT_SIZE) {
    val annotations = attributeAnnotations()
    val spans = getSpans(0, length, TextAttributeSpan::class.java)
    if (annotations.isEmpty() && spans.isEmpty()) return

    val currentSpans = spans.filter { span ->
        val isCurrent = span.defaultSize == defaultSize && rangeOf(span) == rangeOf(span.annotation)
        if (!isCurrent) removeSpan(span)
        isCurrent
    }
    val displayedAnnotations = currentSpans.map { it.annotation }
    annotations.filter { (_, annotation) -> displayedAnnotations.none { it === annotation } }
        .forEach { (attribute, annotation) ->
            val range = rangeOf(annotation)
            val priority = if (attribute == TextAttribute.HIGHLIGHT) HIGHLIGHT_PRIORITY else 0
            if (range.isEmpty) {
                removeSpan(annotation)
            } else {
                setSpan(
                    TextAttributeSpan(annotation, attribute, defaultSize),
                    range.start,
                    range.end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE or priority,
                )
            }
        }
}
