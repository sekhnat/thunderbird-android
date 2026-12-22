package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.SpannedString

/**
 * Recognizes spreadsheet cells that were copied as plain text.
 */
internal object TabSeparatedText {
    /**
     * @return `null` if [text] doesn't look like it is from a spreadsheet. Text that contains tabs for other reasons,
     *   like indented lines, is not a table.
     */
    fun parse(text: String): Table? {
        val rows = Parser(text.replace("\r\n", "\n").replace('\r', '\n').removeSuffix("\n")).parse()
        val columnCount = rows.first().size
        val isTable = rows.size > 1 && columnCount > 1 && rows.all { it.size == columnCount }
        val isIndentation = rows.all { it.first().isBlank() }
        if (!isTable || isIndentation) return null

        val cells = rows.flatMapIndexed { row, values ->
            values.mapIndexed { column, value -> TableCell(SpannedString(value.trim()), row, column) }
        }
        return Table(rows.size, columnCount, cells)
    }

    private class Parser(private val text: String) {
        private var position = 0

        fun parse(): List<List<String>> {
            val rows = mutableListOf(mutableListOf(readValue()))
            while (position < text.length) {
                if (text[position++] == '\t') {
                    rows.last() += readValue()
                } else {
                    rows += mutableListOf(readValue())
                }
            }
            return rows
        }

        private fun readValue(): String = readQuotedValue() ?: readUntilSeparator()

        private fun readUntilSeparator(): String {
            val end = text.indexOfAny(charArrayOf('\t', '\n'), position).takeIf { it >= 0 } ?: text.length
            return text.substring(position, end).also { position = end }
        }

        /**
         * Spreadsheets only put quotes around values that contain separators. Other quotes are part of the value.
         */
        private fun readQuotedValue(): String? {
            val value = findClosingQuote()?.let { text.substring(position + 1, it) }
            if (value == null || value.none { it == '\t' || it == '\n' }) return null

            position += value.length + 2
            return value.replace("\"\"", "\"")
        }

        /**
         * Finds the quote at the end of the value. Quotes that are part of the value are doubled.
         */
        private fun findClosingQuote(): Int? {
            if (text.getOrNull(position) != '"') return null

            var end = text.indexOf('"', position + 1)
            while (end >= 0 && text.getOrNull(end + 1) == '"') end = text.indexOf('"', end + 2)
            return end.takeIf { it >= 0 && text.getOrElse(it + 1) { '\n' } in "\t\n" }
        }
    }
}
