package net.thunderbird.feature.search.legacy.sql

private val QUOTATION_MARKS = charArrayOf('"', '\u201C', '\u201D', '\u201E')
private const val CONTROL_CHARACTER_LIMIT = ' '
private const val MAX_TERMS = 32

/**
 * Splits what the user typed into the words and phrases to look for.
 *
 * Text between quotation marks is a phrase. Nothing else has a special meaning.
 *
 * @property terms The words and phrases a message must contain. It is empty if the query has no letters and digits.
 */
internal class SearchTerms private constructor(val terms: List<SearchTerm>) {
    companion object {
        fun parse(query: String): SearchTerms {
            val parts = query.replaceControlCharacters().split(*QUOTATION_MARKS)
            val terms = parts.flatMapIndexed { index, part ->
                val isQuoted = index % 2 == 1 && index < parts.lastIndex
                if (isQuoted) listOf(part.toTerm(isPhrase = true)) else part.split(' ').map { it.toTerm() }
            }
            return SearchTerms(terms.filterNotNull().distinct().take(MAX_TERMS))
        }

        private fun String.replaceControlCharacters(): String {
            return map { if (it < CONTROL_CHARACTER_LIMIT || it.isWhitespace()) ' ' else it }.joinToString("")
        }

        private fun String.toTerm(isPhrase: Boolean = false): SearchTerm? {
            return trim { !it.isWordCharacter() }.ifEmpty { null }?.let { SearchTerm(it, isPhrase) }
        }

        /** Characters outside of the basic plane consist of two surrogates. */
        private fun Char.isWordCharacter() = isLetterOrDigit() || isSurrogate() || category in MARKS

        private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)
    }
}

/**
 * @property isPhrase Whether the text must occur exactly like this. Otherwise, words can also just start with it.
 */
internal data class SearchTerm(val text: String, val isPhrase: Boolean) {
    /**
     * Quoted, so the database doesn't interpret anything. It splits the text into words like the text of the messages.
     */
    val fulltextExpression: String
        get() {
            val escapedText = text.replace('*', ' ').replace('^', ' ')
            return if (isPhrase) "\"$escapedText\"" else "\"$escapedText*\""
        }
}
