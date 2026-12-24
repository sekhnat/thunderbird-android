package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.annotation.SuppressLint
import android.graphics.Rect
import android.text.Annotation
import android.text.Editable
import android.text.Spanned
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.EditText

/**
 * Displays the tables in the text of [editText].
 */
internal class TablePreviews(private val editText: EditText) {
    /** Called with the table the user tapped on, or `null` if there is none at that position. */
    var onClick: ((Annotation?) -> Unit)? = null
        @SuppressLint("ClickableViewAccessibility") // Doesn't consume the events, so the view still handles clicks.
        set(value) {
            field = value
            if (value == null) {
                editText.setOnTouchListener(null)
            } else {
                editText.setOnTouchListener { _, event ->
                    gestureDetector.onTouchEvent(event)
                    false
                }
            }
        }

    private val gestureDetector = GestureDetector(
        editText.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(event: MotionEvent): Boolean {
                val table = findTable(event)
                editText.post { onClick?.invoke(table) }
                return false
            }
        },
    )

    private val availableWidth: Int
        get() {
            // The text is measured before the view has a width.
            val width = editText.width.takeIf { it > 0 } ?: editText.resources.displayMetrics.widthPixels
            return maxOf(1, width - editText.totalPaddingLeft - editText.totalPaddingRight)
        }

    init {
        editText.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft && editText.text.hasTables()) {
                editText.post { measureAgain(editText.text) }
            }
        }
    }

    /**
     * Adds previews for new tables, and removes the ones of tables that no longer exist.
     */
    fun update(text: Editable, defaultSize: Int) {
        val annotations = text.tableAnnotations()
        val spans = text.getSpans(0, text.length, TableSpan::class.java)
        val currentSpans = spans.filter { span ->
            span.defaultSize == defaultSize && annotations.any { it === span.annotation }
        }
        (spans.toList() - currentSpans.toSet()).forEach { text.removeSpan(it) }
        annotations.filter { annotation -> currentSpans.none { it.annotation === annotation } }.forEach { annotation ->
            val range = text.rangeOf(annotation)
            val table = annotation.toTable()
            if (table == null) {
                text.delete(range.start, range.end)
            } else {
                val span = TableSpan(annotation, table, defaultSize, editText.resources) { availableWidth }
                text.setSpan(span, range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    /**
     * The area of the table in the coordinates of the view.
     */
    fun boundsOf(annotation: Annotation): Rect? {
        val position = editText.text.getSpanStart(annotation)
        val layout = editText.layout
        if (position < 0 || layout == null) return null

        val line = layout.getLineForOffset(position)
        return Rect(
            layout.getLineLeft(line).toInt(),
            layout.getLineTop(line),
            layout.getLineRight(line).toInt(),
            layout.getLineBottom(line),
        ).apply {
            offset(
                editText.totalPaddingLeft - editText.scrollX,
                editText.totalPaddingTop - editText.scrollY,
            )
        }
    }

    private fun findTable(event: MotionEvent): Annotation? {
        return editText.text.tableAnnotations().firstOrNull { annotation ->
            boundsOf(annotation)?.contains(event.x.toInt(), event.y.toInt()) == true
        }
    }

    private fun measureAgain(text: Editable) {
        text.getSpans(0, text.length, TableSpan::class.java).forEach { span ->
            val range = text.rangeOf(span)
            text.removeSpan(span)
            text.setSpan(span, range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
