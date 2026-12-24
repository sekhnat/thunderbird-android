package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.annotation.SuppressLint
import android.graphics.Rect
import android.text.Annotation
import android.text.Editable
import android.text.Layout
import android.text.Spanned
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.EditText

/** The character that is displayed as a table or picture. */
internal const val OBJECT_CHARACTER = '\uFFFC'

/**
 * The annotations of all tables and pictures, in the order of the text.
 */
internal fun Spanned.objectAnnotations(start: Int = 0, end: Int = length): List<Annotation> {
    return getSpans(start, end, Annotation::class.java)
        .filter { isObjectAnnotation(it) && getSpanStart(it) in start until end }
        .sortedBy { getSpanStart(it) }
}

internal fun Spanned.isObjectAnnotation(annotation: Annotation): Boolean {
    val range = rangeOf(annotation)
    return (annotation.isTable || annotation.isPicture) &&
        range.end - range.start == 1 &&
        this[range.start] == OBJECT_CHARACTER
}

/**
 * Finds object characters without an annotation. This happens when undo restores removed text.
 */
internal fun Spanned.positionsOfMissingObjects(range: TextRange): List<Int> {
    return (range.start until range.end)
        .filter { this[it] == OBJECT_CHARACTER && objectAnnotations(it, it + 1).isEmpty() }
}

internal fun Editable.setObject(position: Int, annotation: Annotation) {
    setSpan(annotation, position, position + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

/**
 * Finds the table or picture the user taps on.
 */
internal class ObjectClickDetector(
    private val editText: EditText,
    private val onClick: (Annotation?) -> Unit,
) {
    private val gestureDetector = GestureDetector(
        editText.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(event: MotionEvent): Boolean {
                val annotation = editText.text.objectAnnotations().firstOrNull {
                    editText.boundsOf(it)?.contains(event.x.toInt(), event.y.toInt()) == true
                }
                editText.post { onClick(annotation) }
                return false
            }
        },
    )

    init {
        listen()
    }

    @SuppressLint("ClickableViewAccessibility") // Doesn't consume the events, so the view still handles clicks.
    private fun listen() {
        editText.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            false
        }
    }
}

/**
 * The area of a table or picture in the coordinates of the view.
 */
internal fun EditText.boundsOf(annotation: Annotation): Rect? {
    val position = text.getSpanStart(annotation)
    val layout = layout
    if (position < 0 || layout == null) return null

    val bounds = if (annotation.isTable) {
        layout.tableBounds(position)
    } else {
        text.getSpans(position, position + 1, PictureSpan::class.java).firstOrNull()
            ?.let { layout.pictureBounds(position, it) }
    }
    return bounds?.apply { offset(totalPaddingLeft - scrollX, totalPaddingTop - scrollY) }
}

private fun Layout.tableBounds(position: Int): Rect {
    val line = getLineForOffset(position)
    return Rect(getLineLeft(line).toInt(), getLineTop(line), getLineRight(line).toInt(), getLineBottom(line))
}

private fun Layout.pictureBounds(position: Int, picture: PictureSpan): Rect {
    val start = getPrimaryHorizontal(position).toInt()
    val left = if (isRtlCharAt(position)) start - picture.width else start
    val bottom = getLineBaseline(getLineForOffset(position))
    return Rect(left, bottom - picture.height, left + picture.width, bottom)
}

/** The width of the text in pixels. */
internal val EditText.availableTextWidth: Int
    get() {
        // The text is measured before the view has a width.
        val width = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        return maxOf(1, width - totalPaddingLeft - totalPaddingRight)
    }
