package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.SpannableStringBuilder
import android.text.Spanned
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode
import net.thunderbird.feature.mail.message.composer.picture.InlinePicture

private const val NON_BREAKING_SPACE = '\u00A0'
private val COLLAPSIBLE_WHITESPACE = Regex("[ \\t\\r\\n]+")

private val INLINE_STYLES = mapOf(
    "b" to InlineStyle.BOLD,
    "strong" to InlineStyle.BOLD,
    "i" to InlineStyle.ITALIC,
    "em" to InlineStyle.ITALIC,
    "u" to InlineStyle.UNDERLINE,
    "ins" to InlineStyle.UNDERLINE,
    "s" to InlineStyle.STRIKETHROUGH,
    "strike" to InlineStyle.STRIKETHROUGH,
    "del" to InlineStyle.STRIKETHROUGH,
)

/** How browsers display the `<mark>` element. */
private val MARK_CSS = mapOf("background-color" to "yellow")

private val IGNORED_ELEMENTS = setOf("script", "style", "head", "title", "template", "noscript")

/**
 * Reads the supported formatting of HTML.
 *
 * @param isPasting Whether to drop fonts, sizes, colors and alignments, so pasted text looks like the text around it.
 * @param defaultAttributes The attributes text has without its own formatting.
 * @param isReadingCell Whether the content of a table cell is read. Tables inside of it are read as text.
 */
@Suppress("TooManyFunctions")
internal class RichTextHtmlReader(
    private val styleSheet: StyleSheet = StyleSheet(),
    private val isPasting: Boolean = false,
    private val defaultAttributes: Map<TextAttribute, String> = emptyMap(),
    private val isReadingCell: Boolean = false,
) {
    private val lines = mutableListOf<Line>()

    /** The line text is added to, or `null` if the next text starts a new line. */
    private var currentLine: Line? = null

    /** Whether there was a table that is read as text, because it has too many cells. */
    var hasTooLargeTable = false
        private set

    fun read(html: String): Spanned = read(Ksoup.parseBodyFragment(html).body())

    fun read(
        element: Element,
        styles: Set<InlineStyle> = emptySet(),
        attributes: Map<TextAttribute, String> = emptyMap(),
    ): Spanned {
        readChildren(element, Context(styles, attributes))

        val text = SpannableStringBuilder()
        val lineRanges = lines.mapIndexed { index, line ->
            if (index > 0) text.append('\n')
            val start = text.length
            when {
                line.table == null -> text.append(line.finish())
                line.table.isTooLarge -> text.append(line.table.toPlainText { it.toString() })
                else -> text.appendTable(line.table)
            }
            TextRange(start, text.length)
        }
        lineRanges.zip(lines).forEach { (range, line) ->
            if (line.blockStyle != null) text.setBlockStyle(range, line.blockStyle)
            if (line.alignment != null) text.setAlignment(range, line.alignment)
        }
        return text
    }

    private fun readChildren(element: Element, context: Context) {
        element.childNodes().forEach { readNode(it, context) }
    }

    private fun readNode(node: Node, context: Context) {
        when (node) {
            is TextNode -> readText(node.getWholeText(), context)
            is Element -> readElement(node, context)
            else -> Unit
        }
    }

    private fun readElement(element: Element, parentContext: Context) {
        val name = element.normalName()
        val css = readCss(element)
        // Links are usually underlined and have a color. That is not something the user chose.
        val context = if (name == "a") parentContext else parentContext.withElement(element, css)
        val style = INLINE_STYLES[name]
        when {
            name in IGNORED_ELEMENTS || css.isHidden -> Unit

            name == "br" -> {
                currentLine ?: startLine(context)
                currentLine = null
            }

            name == "img" -> readPicture(element, context)

            name == "a" -> readChildren(element, context.withLink(element.attr("href")))

            style != null -> readChildren(element, context.copy(styles = context.styles + style))

            name == "li" -> {
                val isNumbered = element.parent()?.normalName() == "ol"
                val listStyle = if (isNumbered) BlockStyle.NUMBERED_LIST else BlockStyle.BULLETED_LIST
                val listContext = context.copy(blockStyle = listStyle)
                startLine(listContext)
                readChildren(element, listContext)
                currentLine = null
            }

            else -> readContainer(element, context)
        }
    }

    private fun readContainer(element: Element, context: Context) {
        val name = element.normalName()
        when {
            name == "table" && !isReadingCell -> readTable(element, context)
            name == "blockquote" -> readBlock(element, context.copy(blockStyle = BlockStyle.QUOTE))
            element.isBlock() -> readBlock(element, context)
            else -> readChildren(element, context)
        }
    }

    private fun readCss(element: Element): Map<String, String> {
        val elementCss = when (element.normalName()) {
            "font" -> fontElementCss(element.attr("face"), element.attr("size"), element.attr("color"))
            "mark" -> MARK_CSS
            else -> emptyMap()
        }
        return elementCss + styleSheet.stylesOf(element)
    }

    private fun Context.withElement(element: Element, css: Map<String, String>): Context {
        val isBlock = element.isBlock()
        return copy(
            styles = styles.withCss(css),
            attributes = if (isPasting) emptyMap() else attributes.withCss(css, isInline = !isBlock),
            alignment = if (isBlock && !isPasting && !isReadingCell) readAlignment(element, css) else alignment,
        )
    }

    private fun Context.readAlignment(element: Element, css: Map<String, String>): TextAlignment? {
        val value = css["text-align"]
            ?: element.attr("align").lowercase().ifEmpty { null }
            ?: "center".takeIf { element.normalName() == "center" }
        return if (value == null) alignment else TextAlignment.parse(value)
    }

    private fun readTable(element: Element, context: Context) {
        val table = TableHtmlReader(styleSheet, isPasting, defaultAttributes).read(element)
        // Web pages use tables for other things as well, and copying a single cell should only paste its text.
        if (table == null || (isPasting && table.cells.size == 1)) {
            readBlock(element, context)
            return
        }

        element.children().filter { it.normalName() == "caption" }.forEach { readBlock(it, context) }
        lines += Line(table = table)
        hasTooLargeTable = hasTooLargeTable || table.isTooLarge
        currentLine = null
    }

    private fun readBlock(element: Element, context: Context) {
        endLine()
        readChildren(element, context)
        endLine()
    }

    private fun readText(text: String, context: Context) {
        val collapsedText = text.replace(COLLAPSIBLE_WHITESPACE, " ")
        if (collapsedText.isBlank() && NON_BREAKING_SPACE !in collapsedText && currentLine?.isEmpty != false) return

        val line = currentLine ?: startLine(context)
        line.append(collapsedText, context, context.attributes.withoutDefaults(defaultAttributes))
    }

    private fun readPicture(element: Element, context: Context) {
        val picture = if (isPasting || isReadingCell) {
            null
        } else {
            readPicture(element.attr("src"), element.attr("width"), element.attr("height"))
        }
        if (picture != null) (currentLine ?: startLine(context)).append(picture, context)
    }

    private fun startLine(context: Context): Line {
        return Line(context.blockStyle, context.alignment).also {
            lines += it
            currentLine = it
        }
    }

    private fun endLine() {
        // Keeps an empty line, because it belongs to a list item that starts with a block element.
        if (currentLine?.isEmpty == false) currentLine = null
    }

    private data class Context(
        val styles: Set<InlineStyle> = emptySet(),
        val attributes: Map<TextAttribute, String> = emptyMap(),
        val linkUrl: String? = null,
        val blockStyle: BlockStyle? = null,
        val alignment: TextAlignment? = null,
    ) {
        fun withLink(url: String) = if (LinkUrl.isSafe(url)) copy(linkUrl = url) else this
    }

    private class Line(
        val blockStyle: BlockStyle? = null,
        val alignment: TextAlignment? = null,
        val table: Table? = null,
    ) {
        private val text = SpannableStringBuilder()

        val isEmpty: Boolean get() = text.isEmpty()

        fun append(collapsedText: String, context: Context, attributes: Map<TextAttribute, String>) {
            val start = text.length
            text.append(if (isEmpty || text.last() == ' ') collapsedText.removePrefix(" ") else collapsedText)
            context.styles.forEach { text.setStyle(it, start, text.length, isEnabled = true) }
            attributes.forEach { (attribute, value) -> text.setAttribute(attribute, start, text.length, value) }
            if (context.linkUrl != null) appendLink(start, context.linkUrl)
        }

        fun append(picture: InlinePicture, context: Context) {
            val start = text.length
            text.appendPicture(picture)
            if (context.linkUrl != null) appendLink(start, context.linkUrl)
        }

        private fun appendLink(start: Int, url: String) {
            // Extends the link instead of adding another one if only the style changed.
            val previousLink = text.links(start, start).firstOrNull { it.range.end == start && it.url == url }
            text.setLink(previousLink?.range?.start ?: start, text.length, url)
        }

        fun finish(): CharSequence {
            if (text.isNotEmpty() && text.last() == ' ') text.delete(text.length - 1, text.length)
            for (index in text.indices) {
                if (text[index] == NON_BREAKING_SPACE) text.replace(index, index + 1, " ")
            }
            return text
        }
    }
}
