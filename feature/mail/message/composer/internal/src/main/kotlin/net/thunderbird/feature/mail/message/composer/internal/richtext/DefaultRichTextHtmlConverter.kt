package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.Spanned
import android.text.SpannedString
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.safety.Safelist
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.RichTextHtmlConverter

private val INLINE_ELEMENTS = arrayOf("a", "b", "strong", "i", "em", "u", "ins", "s", "strike", "del", "span", "br")
private val LIST_ELEMENTS = arrayOf("ul", "ol")
private val BLOCK_ELEMENTS = arrayOf("div", "blockquote", "li", *LIST_ELEMENTS)
private val TABLE_ELEMENTS = arrayOf("table", "tbody", "tr", "td")

internal class DefaultRichTextHtmlConverter : RichTextHtmlConverter {
    private val safelist = Safelist.none()
        .addTags(*INLINE_ELEMENTS, *BLOCK_ELEMENTS, *TABLE_ELEMENTS)
        .addAttributes(":all", "dir")
        .addAttributes("a", "href")
        .addAttributes("span", "style")
        .addAttributes("div", "style")
        .addAttributes("li", "style")
        .addAttributes("blockquote", "style")
        .addAttributes("table", "style", "width")
        .addAttributes("td", "style", "colspan", "rowspan", "width")
        .addTags("img")
        .addAttributes("img", "src", "width", "height", "style", "alt")
        .addProtocols("a", "href", *SAFE_LINK_SCHEMES)
        .addProtocols("img", "src", "cid")

    private val outputSettings = Document.OutputSettings().prettyPrint(false)

    override fun toHtml(text: CharSequence, defaultStyle: DefaultTextStyle): String {
        if (text.isEmpty()) return ""

        val html = RichTextHtmlWriter(text, defaultStyle.toAttributes().toCss()).write()
        return Ksoup.clean(bodyHtml = html, safelist = safelist, baseUri = "", outputSettings = outputSettings)
    }

    override fun toPlainText(text: CharSequence): String {
        val spanned = text as? Spanned ?: SpannedString(text)
        var number = 0
        return spanned.lineRanges().joinToString(separator = "\n") { line ->
            val table = spanned.tableAt(line.start)
            if (table != null) return@joinToString table.toPlainText(::toPlainText)

            val style = spanned.blockStyleAt(line.start)
            number = if (style == BlockStyle.NUMBERED_LIST) number + 1 else 0
            val prefix = when (style) {
                BlockStyle.BULLETED_LIST -> "* "
                BlockStyle.NUMBERED_LIST -> "$number. "
                BlockStyle.QUOTE -> "> "
                null -> ""
            }
            prefix + spanned.lineWithLinkTargets(line)
        }
    }

    override fun fromHtml(html: String, defaultStyle: DefaultTextStyle): Spanned {
        return RichTextHtmlReader(defaultAttributes = defaultStyle.toAttributes()).read(html)
    }

    override fun hasFormatting(text: CharSequence): Boolean {
        if (text !is Spanned || text.isEmpty()) return false

        return InlineStyle.entries.any { text.styleSpans(it, 0, text.length).isNotEmpty() } ||
            text.links(0, text.length).isNotEmpty() ||
            text.hasAttributes() ||
            text.objectAnnotations().isNotEmpty() ||
            text.hasFormattedLines()
    }

    private fun Spanned.hasFormattedLines(): Boolean {
        return (hasBlocks() || hasAlignments()) &&
            lineRanges().any { !it.isEmpty && (blockStyleAt(it.start) != null || alignmentAt(it.start) != null) }
    }

    override fun isFullySupported(html: String): Boolean {
        return Ksoup.parseBodyFragment(html).body().getAllElements().drop(1).all { element ->
            isSupportedElement(element) && element.attributes().all { isSupportedAttribute(element, it.key, it.value) }
        }
    }

    private fun isSupportedElement(element: Element): Boolean {
        val parent = element.parent()?.normalName()
        return when (element.normalName()) {
            in INLINE_ELEMENTS -> parent !in LIST_ELEMENTS
            "li" -> parent in LIST_ELEMENTS
            "div" -> parent == "body" || parent == "div" || parent == "blockquote"
            in BLOCK_ELEMENTS -> parent == "body" || parent == "div"
            else -> false
        }
    }

    private fun isSupportedAttribute(element: Element, name: String, value: String): Boolean = when (name) {
        "dir" -> value == "auto"
        "href" -> element.normalName() == "a" && LinkUrl.isSafe(value)
        "style" -> isSupportedStyle(element, value)
        else -> false
    }

    /**
     * Other styles could be written differently, so only the ones this class writes are supported.
     */
    private fun isSupportedStyle(element: Element, value: String): Boolean = when (element.normalName()) {
        "blockquote" -> value == QUOTE_CSS

        "div", "li" -> value == TextAlignment.CENTER.toCss() || value == TextAlignment.RIGHT.toCss()

        "span" -> {
            val css = StyleSheet().stylesOf(element)
            emptyMap<TextAttribute, String>().withCss(css, isInline = true).withoutDefaults(emptyMap()).toCss() == value
        }

        else -> false
    }

    private fun Spanned.lineWithLinkTargets(line: TextRange): String {
        val result = StringBuilder(subSequence(line.start, line.end))
        links(line.start, line.end)
            .filter { it.range.end in line.start + 1..line.end }
            .sortedByDescending { it.range.end }
            .forEach { link ->
                val linkText = subSequence(link.range.start, link.range.end).toString()
                if (linkText != link.url && "mailto:$linkText" != link.url) {
                    result.insert(link.range.end - line.start, " <${link.url}>")
                }
            }
        return result.filterNot { it == OBJECT_CHARACTER }.toString()
    }
}
