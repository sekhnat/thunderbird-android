package net.thunderbird.feature.mail.message.composer.internal.richtext

import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element

private const val MIN_BOLD_WEIGHT = 600

private val COMMENT_REGEX = Regex("""/\*.*?\*/|<!--|-->""", RegexOption.DOT_MATCHES_ALL)
private val RULE_REGEX = Regex("""([^{}]+)\{([^{}]*)\}""")
private val SIMPLE_SELECTOR_REGEX = Regex("""[a-z0-9]*(\.[A-Za-z0-9_-]+)?""")

/**
 * The subset of CSS needed to read pasted tables. Spreadsheets describe most of the formatting with classes.
 *
 * Supports inline styles and the selectors `tag`, `.class` and `tag.class`.
 */
internal class StyleSheet private constructor(private val rules: Map<String, Map<String, String>>) {
    constructor() : this(emptyMap())

    fun stylesOf(element: Element): Map<String, String> {
        val tag = element.normalName()
        val classNames = if (rules.isEmpty()) emptySet() else element.classNames()
        val selectors = listOf(tag) + classNames.map { ".$it" } + classNames.map { "$tag.$it" }
        return selectors.mapNotNull { rules[it] }.fold(emptyMap<String, String>()) { styles, rule -> styles + rule } +
            parseDeclarations(element.attr("style"))
    }

    companion object {
        fun of(document: Document): StyleSheet {
            val rules = mutableMapOf<String, Map<String, String>>()
            document.getElementsByTag("style").forEach { element ->
                RULE_REGEX.findAll(element.data().replace(COMMENT_REGEX, "")).forEach { match ->
                    val (selectors, declarations) = match.destructured
                    selectors.split(',').map { it.trim() }
                        .filter { it.isNotEmpty() && SIMPLE_SELECTOR_REGEX.matches(it) }
                        .forEach { rules[it] = rules[it].orEmpty() + parseDeclarations(declarations) }
                }
            }
            return StyleSheet(rules)
        }

        private fun parseDeclarations(declarations: String): Map<String, String> {
            return declarations.split(';')
                .filter { ':' in it }
                .associate { declaration ->
                    val value = declaration.substringAfter(':').lowercase().replace("!important", "").trim()
                    declaration.substringBefore(':').trim().lowercase() to value
                }
        }
    }
}

/**
 * Whether the element is not displayed, or is a comment on a cell. Spreadsheets add these as visible text.
 */
internal val Map<String, String>.isHidden: Boolean
    get() = this["display"] == "none" || this["mso-element"].orEmpty().startsWith("comment")

/**
 * Adds or removes the styles that are set by CSS properties.
 */
internal fun Set<InlineStyle>.withCss(css: Map<String, String>): Set<InlineStyle> {
    val styles = toMutableSet()
    css["font-weight"]?.let { weight ->
        val isBold = weight == "bold" || weight == "bolder" || (weight.toIntOrNull() ?: 0) >= MIN_BOLD_WEIGHT
        styles.setEnabled(InlineStyle.BOLD, isBold)
    }
    css["font-style"]?.let { fontStyle ->
        styles.setEnabled(InlineStyle.ITALIC, fontStyle.startsWith("italic") || fontStyle.startsWith("oblique"))
    }
    listOfNotNull(css["text-decoration"], css["text-decoration-line"]).forEach { decoration ->
        if ("underline" in decoration) styles += InlineStyle.UNDERLINE
        if ("line-through" in decoration) styles += InlineStyle.STRIKETHROUGH
    }
    return styles
}

private fun MutableSet<InlineStyle>.setEnabled(style: InlineStyle, isEnabled: Boolean) {
    if (isEnabled) add(style) else remove(style)
}
