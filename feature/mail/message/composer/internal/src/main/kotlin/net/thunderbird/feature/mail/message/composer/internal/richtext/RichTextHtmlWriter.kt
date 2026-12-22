package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spanned
import android.text.SpannedString

internal const val QUOTE_CSS = "margin:0 0 0 0.8ex;border-left:1px solid #ccc;padding-left:1ex"

private const val NON_BREAKING_SPACE = '\u00A0'
private const val OBJECT_REPLACEMENT_CHARACTER = '\uFFFC'

/**
 * Writes styled text as HTML fragment.
 */
internal class RichTextHtmlWriter(text: CharSequence) {
    private val text: Spanned = text as? Spanned ?: SpannedString(text)
    private val html = StringBuilder()
    private var isPreviousCharacterSpace = false

    fun write(): String {
        val lines = text.lineRanges().map { Line(it, text.blockStyleAt(it.start), text.tableAt(it.start)) }
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            if (line.table == null) {
                val block = lines.drop(index).takeWhile { it.table == null && it.style == line.style }.map { it.range }
                appendBlock(line.style, block)
                index += block.size
            } else {
                html.append(line.table.toHtml(isCompact = false))
                index++
            }
        }
        return html.toString()
    }

    /**
     * Writes the content of a table cell. Unlike [write], doesn't add an element around text without lists and quotes.
     */
    fun writeCell(): String {
        if (text.hasBlocks()) return write()

        text.lineRanges().forEachIndexed { index, line ->
            if (index > 0) html.append("<br>")
            appendLine(line)
        }
        return html.toString()
    }

    private fun appendBlock(style: BlockStyle?, lines: List<TextRange>) {
        when (style) {
            BlockStyle.BULLETED_LIST -> appendList("ul", lines)

            BlockStyle.NUMBERED_LIST -> appendList("ol", lines)

            BlockStyle.QUOTE -> {
                html.append("""<blockquote dir="auto" style="$QUOTE_CSS">""")
                appendLines(lines)
                html.append("</blockquote>")
            }

            null -> {
                html.append("""<div dir="auto">""")
                appendLines(lines)
                html.append("</div>")
            }
        }
    }

    private fun appendList(tag: String, lines: List<TextRange>) {
        html.append("""<$tag dir="auto">""")
        lines.forEach { line ->
            html.append("<li>")
            appendLine(line)
            html.append("</li>")
        }
        html.append("</$tag>")
    }

    private fun appendLines(lines: List<TextRange>) {
        lines.forEachIndexed { index, line ->
            if (index > 0) html.append("<br>")
            appendLine(line)
        }
        // A line break at the end of a block is not displayed, so an empty last line needs its own.
        if (lines.last().isEmpty) html.append("<br>")
    }

    private fun appendLine(line: TextRange) {
        isPreviousCharacterSpace = true

        val links = findLinks(line)
        val openTags = ArrayDeque<Tag>()
        findSegments(line, links).forEach { segment ->
            val tags = findTags(segment, links)
            while (openTags != tags.take(openTags.size)) {
                html.append(openTags.removeLast().closingTag)
            }
            tags.drop(openTags.size).forEach { tag ->
                html.append(tag.openingTag)
                openTags.addLast(tag)
            }
            appendEncoded(segment)
        }
        while (openTags.isNotEmpty()) {
            html.append(openTags.removeLast().closingTag)
        }
    }

    private fun findLinks(line: TextRange): List<LinkRange> {
        val links = text.links(line.start, line.end).filter { LinkUrl.isSafe(it.url) }
        val plainTextLinks = LinkUrl.findIn(text.subSequence(line.start, line.end))
            .map { it.copy(range = TextRange(line.start + it.range.start, line.start + it.range.end)) }
            .filter { link -> links.none { it.range.start < link.range.end && it.range.end > link.range.start } }
        return links + plainTextLinks
    }

    /**
     * Splits a line at all positions where the formatting changes.
     */
    private fun findSegments(line: TextRange, links: List<LinkRange>): List<TextRange> {
        val styleRanges = InlineStyle.entries
            .flatMap { style -> text.styleSpans(style, line.start, line.end) }
            .map { text.rangeOf(it) }
        return (styleRanges + links.map { it.range } + line)
            .flatMap { listOf(it.start, it.end) }
            .map { it.coerceIn(line.start, line.end) }
            .distinct()
            .sorted()
            .zipWithNext { start, end -> TextRange(start, end) }
    }

    private fun findTags(segment: TextRange, links: List<LinkRange>): List<Tag> {
        val link = links.firstOrNull { segment.start in it.range }
        val styles = InlineStyle.entries.filter { text.hasStyle(it, segment.start, segment.end) }
        return listOfNotNull(link?.let { Tag("a", """ href="${encodeAttribute(it.url)}"""") }) +
            styles.map { Tag(it.htmlTag) }
    }

    private fun appendEncoded(range: TextRange) {
        for (index in range.start until range.end) {
            val character = text[index]
            when (character) {
                '&' -> html.append("&amp;")
                '<' -> html.append("&lt;")
                '>' -> html.append("&gt;")
                ' ' -> html.append(if (isPreviousCharacterSpace) NON_BREAKING_SPACE else ' ')
                '\r', OBJECT_REPLACEMENT_CHARACTER -> Unit
                else -> html.append(character)
            }
            isPreviousCharacterSpace = character == ' ' && !isPreviousCharacterSpace
        }
    }

    private fun encodeAttribute(value: String): String {
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
    }

    private class Line(val range: TextRange, val style: BlockStyle?, val table: Table?)

    private data class Tag(val name: String, val attributes: String = "") {
        val openingTag get() = "<$name$attributes>"
        val closingTag get() = "</$name>"
    }
}
