package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Editable
import android.text.Spanned
import android.widget.EditText

/**
 * Displays the tables in the text of [editText].
 */
internal class TablePreviews(private val editText: EditText) {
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
                val span = TableSpan(annotation, table, defaultSize, editText.resources) { editText.availableTextWidth }
                text.setSpan(span, range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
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
