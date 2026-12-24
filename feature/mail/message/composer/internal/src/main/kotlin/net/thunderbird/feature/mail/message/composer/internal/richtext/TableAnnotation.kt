package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Annotation
import android.text.SpannableStringBuilder
import android.text.Spanned
import com.fleeksoft.ksoup.Ksoup

/**
 * A table is a single character on its own line. The annotation of that character contains the table as HTML, so it
 * survives when the system saves and restores the text, or puts it on the clipboard.
 */
private const val TABLE_ANNOTATION_KEY = "net.thunderbird.richtext.table"

internal fun SpannableStringBuilder.appendTable(table: Table) {
    val annotation = createTableAnnotation(table.toHtml(isCompact = true))
    append(OBJECT_CHARACTER.toString(), annotation, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

/**
 * The annotations of all tables, in the order of the text.
 */
internal fun Spanned.tableAnnotations(start: Int = 0, end: Int = length): List<Annotation> {
    return objectAnnotations(start, end).filter { it.isTable }
}

internal val Annotation.isTable: Boolean get() = key == TABLE_ANNOTATION_KEY

internal fun Spanned.hasTables(): Boolean = tableAnnotations().isNotEmpty()

internal fun Spanned.tableAt(position: Int): Table? = tableAnnotations(position, position + 1).firstOrNull()?.toTable()

internal fun createTableAnnotation(html: String) = Annotation(TABLE_ANNOTATION_KEY, html)

internal fun Annotation.toTable(): Table? = readTable(value)

/**
 * Reads a table from its HTML. That also makes sure the content is safe, because it can come from other apps.
 */
internal fun readTable(html: String): Table? {
    val element = Ksoup.parseBodyFragment(html).getElementsByTag("table").firstOrNull() ?: return null
    return TableHtmlReader(StyleSheet(), isPasting = false).read(element)
}

/**
 * How much the tables add to the size of the text when the system saves it.
 */
internal val Spanned.tableHtmlLength: Int get() = tableAnnotations().sumOf { it.value.length }
