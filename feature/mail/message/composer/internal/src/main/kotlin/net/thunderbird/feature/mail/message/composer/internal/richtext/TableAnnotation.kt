package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import com.fleeksoft.ksoup.Ksoup

/**
 * A table is a single character on its own line. The annotation of that character contains the table as HTML, so it
 * survives when the system saves and restores the text, or puts it on the clipboard.
 */
private const val TABLE_ANNOTATION_KEY = "net.thunderbird.richtext.table"
private const val TABLE_CHARACTER = '\uFFFC'

internal fun SpannableStringBuilder.appendTable(table: Table) {
    val annotation = Annotation(TABLE_ANNOTATION_KEY, table.toHtml(isCompact = true))
    append(TABLE_CHARACTER.toString(), annotation, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

/**
 * The annotations of all tables, in the order of the text.
 */
internal fun Spanned.tableAnnotations(start: Int = 0, end: Int = length): List<Annotation> {
    return getSpans(start, end, Annotation::class.java)
        .filter { isTableAnnotation(it) && getSpanStart(it) in start until end }
        .sortedBy { getSpanStart(it) }
}

internal fun Spanned.isTableAnnotation(annotation: Annotation): Boolean {
    val range = rangeOf(annotation)
    return annotation.key == TABLE_ANNOTATION_KEY &&
        range.end - range.start == 1 &&
        this[range.start] == TABLE_CHARACTER
}

internal fun Spanned.hasTables(): Boolean = tableAnnotations().isNotEmpty()

internal fun Spanned.tableAt(position: Int): Table? = tableAnnotations(position, position + 1).firstOrNull()?.toTable()

/**
 * Reads the table from its HTML. That also makes sure the content is safe, because it can come from other apps.
 */
internal fun Annotation.toTable(): Table? {
    val element = Ksoup.parseBodyFragment(value).getElementsByTag("table").firstOrNull() ?: return null
    return TableHtmlReader(StyleSheet(), isPasting = false).read(element)
}

/**
 * How much the tables add to the size of the text when the system saves it.
 */
internal val Spanned.tableHtmlLength: Int get() = tableAnnotations().sumOf { it.value.length }

/**
 * Finds table characters without a table. This happens when undo restores the text of a removed table.
 */
internal fun Spanned.positionsOfMissingTables(range: TextRange): List<Int> {
    return (range.start until range.end)
        .filter { this[it] == TABLE_CHARACTER && tableAnnotations(it, it + 1).isEmpty() }
}

internal fun Editable.setTable(position: Int, annotation: Annotation) {
    setSpan(annotation, position, position + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}
