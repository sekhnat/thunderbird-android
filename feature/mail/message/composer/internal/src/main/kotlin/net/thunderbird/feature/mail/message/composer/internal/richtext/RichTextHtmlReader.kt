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
 * Reads the supported formatting of an HTML fragment.
 */
internal class RichTextHtmlReader {
    private val lines = mutableListOf<Line>()

    /** The line text is added to, or `null` if the next text starts a new line. */
    private var currentLine: Line? = null

    fun read(html: String): Spanned {
        readChildren(Ksoup.parseBodyFragment(html).body(), Context())

        val text = SpannableStringBuilder()
        val blockStyles = lines.mapIndexed { index, line ->
            if (index > 0) text.append('\n')
            val start = text.length
            text.append(line.finish())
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

    private fun readElement(element: Element, context: Context) {
        val name = element.normalName()
        val style = INLINE_STYLES[name]
        when {
            name in IGNORED_ELEMENTS -> Unit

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

            name == "blockquote" -> readBlock(element, context.copy(blockStyle = BlockStyle.QUOTE))

            element.isBlock() -> readBlock(element, context)

            else -> readChildren(element, context)
        }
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
    }

    private class Line(val blockStyle: BlockStyle?) {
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
