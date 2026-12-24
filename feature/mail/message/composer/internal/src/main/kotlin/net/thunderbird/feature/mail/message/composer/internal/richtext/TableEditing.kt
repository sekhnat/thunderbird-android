package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.Editable
import android.text.Selection
import android.text.SpannableStringBuilder
import android.text.Spanned

/**
 * Replaces tables with tab-separated text.
 */
internal fun CharSequence.withTablesAsText(cellToPlainText: (CharSequence) -> String): CharSequence {
    if (this !is Spanned || !hasTables()) return this

    val text = SpannableStringBuilder(this)
    text.tableAnnotations().forEach { text.replaceTableWithText(it, cellToPlainText) }
    return text
}

internal fun Editable.replaceTableWithText(annotation: Annotation, cellToPlainText: (CharSequence) -> String) {
    val range = rangeOf(annotation)
    val tableText = annotation.toTable()?.toPlainText(cellToPlainText).orEmpty()
    removeSpan(annotation)
    replace(range.start, range.end, tableText)
}

/**
 * Makes sure each table is on its own line, and not affected by the formatting of the text around it.
 */
internal fun Editable.normalizeTables(textSize: Float) {
    val annotations = tableAnnotations()
    annotations.forEach { annotation ->
        val range = rangeOf(annotation)
        CharacterFormat.entries.forEach { setFormat(it, range.start, range.end, value = null) }
        insertLineBreakBefore(getSpanEnd(annotation))
        insertLineBreakBefore(getSpanStart(annotation))
    }
    if (hasBlocks()) {
        annotations.map { getSpanStart(it) }.filter { blockStyleAt(it) != null }.forEach { position ->
            setBlockStyle(TextRange(position, position), style = null, textSize)
        }
    }
}

/**
 * Separates a table from the text next to it. The cursor stays in front of the line break, so text typed in front of a
 * table continues on the same line.
 */
private fun Editable.insertLineBreakBefore(position: Int) {
    val isInsideOfLine = position in 1 until length && this[position - 1] != '\n' && this[position] != '\n'
    if (!isInsideOfLine) return

    val selection = TextRange(Selection.getSelectionStart(this), Selection.getSelectionEnd(this))
    insert(position, "\n")
    if (selection == TextRange(position, position)) Selection.setSelection(this, position)
}

/**
 * Replaces [range] and moves the cursor behind the new text. Tables in [newText] are put on their own lines, and there
 * is always a line to continue typing after them.
 */
internal fun Editable.replaceWithLines(range: TextRange, newText: CharSequence) {
    val content = SpannableStringBuilder(newText)
    val tablePositions = content.tableAnnotations().map { content.getSpanStart(it) }
    var cursorOffset = 0
    if (content.length - 1 in tablePositions) {
        if (range.end < length && this[range.end] == '\n') cursorOffset = 1 else content.append("\n")
    }
    if (0 in tablePositions && range.start > 0 && this[range.start - 1] != '\n') content.insert(0, "\n")

    replace(range.start, range.end, content)
    Selection.setSelection(this, minOf(range.start + content.length + cursorOffset, length))
}
