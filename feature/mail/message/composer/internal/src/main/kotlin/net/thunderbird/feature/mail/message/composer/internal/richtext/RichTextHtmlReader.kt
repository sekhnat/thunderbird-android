package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.SpannableStringBuilder
import android.text.Spanned
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode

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

private val IGNORED_ELEMENTS = setOf("script", "style", "head", "title", "template", "noscript")

/**
 * Reads the supported formatting of HTML.
 *
 * @param styleSheet Used to read formatting from CSS. If it is `null`, this is only done for tables.
 * @param isReadingCell Whether the content of a table cell is read. Tables inside of it are read as text.
 */
internal class RichTextHtmlReader(
    private val styleSheet: StyleSheet? = null,
    private val isReadingCell: Boolean = false,
) {
    private val lines = mutableListOf<Line>()

    /** The line text is added to, or `null` if the next text starts a new line. */
    private var currentLine: Line? = null

    /** Whether there was a table that is read as text, because it has too many cells. */
    var hasTooLargeTable = false
        private set

    fun read(html: String): Spanned = read(Ksoup.parseBodyFragment(html).body())

    fun read(element: Element, styles: Set<InlineStyle> = emptySet()): Spanned {
        readChildren(element, Context(styles))

        val text = SpannableStringBuilder()
        val blockStyles = lines.mapIndexed { index, line ->
            if (index > 0) text.append('\n')
            val start = text.length
            when {
                line.table == null -> text.append(line.finish())
                line.table.isTooLarge -> text.append(line.table.toPlainText { it.toString() })
                else -> text.appendTable(line.table)
            }
            TextRange(start, text.length) to line.blockStyle
        }
        blockStyles.forEach { (range, style) ->
            if (style != null) text.setBlockStyle(range, style)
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
        val css = styleSheet?.stylesOf(element).orEmpty()
        // Links are usually underlined. That is not something the user chose.
        val context = if (name == "a") parentContext else parentContext.withCss(css)
        val style = INLINE_STYLES[name]
        when {
            name in IGNORED_ELEMENTS || css.isHidden -> Unit

            name == "br" -> {
                currentLine ?: startLine(context)
                currentLine = null
            }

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

            name == "table" && !isReadingCell -> readTable(element, context)

            name == "blockquote" -> readBlock(element, context.copy(blockStyle = BlockStyle.QUOTE))

            element.isBlock() -> readBlock(element, context)

            else -> readChildren(element, context)
        }
    }

    private fun readTable(element: Element, context: Context) {
        val table = TableHtmlReader(styleSheet ?: StyleSheet()).read(element)
        // Web pages use tables for other things as well, and copying a single cell should only paste its text.
        if (table == null || table.cells.size == 1) {
            readBlock(element, context)
            return
        }

        element.children().filter { it.normalName() == "caption" }.forEach { readBlock(it, context) }
        lines += Line(blockStyle = null, table)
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
        line.append(collapsedText, context)
    }

    private fun startLine(context: Context): Line {
        return Line(context.blockStyle).also {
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
        val linkUrl: String? = null,
        val blockStyle: BlockStyle? = null,
    ) {
        fun withLink(url: String) = if (LinkUrl.isSafe(url)) copy(linkUrl = url) else this

        fun withCss(css: Map<String, String>) = if (css.isEmpty()) this else copy(styles = styles.withCss(css))
    }

    private class Line(val blockStyle: BlockStyle?, val table: Table? = null) {
        private val text = SpannableStringBuilder()

        val isEmpty: Boolean get() = text.isEmpty()

        fun append(collapsedText: String, context: Context) {
            val start = text.length
            text.append(if (isEmpty || text.last() == ' ') collapsedText.removePrefix(" ") else collapsedText)
            context.styles.forEach { text.setStyle(it, start, text.length, isEnabled = true) }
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
