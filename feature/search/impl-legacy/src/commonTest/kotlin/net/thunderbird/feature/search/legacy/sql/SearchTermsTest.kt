package net.thunderbird.feature.search.legacy.sql

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import kotlin.test.Test

class SearchTermsTest {
    @Test
    fun `should look for the beginning of each word`() {
        assertThat(expressions("anna  invo")).containsExactly("\"anna*\"", "\"invo*\"")
    }

    @Test
    fun `should look for exact phrases between quotation marks`() {
        assertThat(expressions("anna \"annual report\" 2024")).containsExactly(
            "\"anna*\"",
            "\"annual report\"",
            "\"2024*\"",
        )
    }

    @Test
    fun `should support curly quotation marks`() {
        assertThat(expressions("\u201Cannual report\u201D")).containsExactly("\"annual report\"")
    }

    @Test
    fun `should ignore a quotation mark without a counterpart`() {
        assertThat(expressions("\"annual rep")).containsExactly("\"annual*\"", "\"rep*\"")
        assertThat(expressions("\"a b\" c\" d")).containsExactly("\"a b\"", "\"c*\"", "\"d*\"")
    }

    @Test
    fun `should not interpret operators`() {
        assertThat(expressions("a OR b* NOT (c) -d ^e NEAR/2 f")).containsExactly(
            "\"a*\"",
            "\"OR*\"",
            "\"b*\"",
            "\"NOT*\"",
            "\"c*\"",
            "\"d*\"",
            "\"e*\"",
            "\"NEAR/2*\"",
            "\"f*\"",
        )
    }

    @Test
    fun `should replace characters with a special meaning inside of words`() {
        assertThat(expressions("a*b^c")).containsExactly("\"a b c*\"")
    }

    @Test
    fun `should keep email addresses together`() {
        assertThat(expressions("<anna.b@domain.example>")).containsExactly("\"anna.b@domain.example*\"")
    }

    @Test
    fun `should ignore words without letters and digits`() {
        assertThat(expressions("salt & pepper")).containsExactly("\"salt*\"", "\"pepper*\"")
        assertThat(expressions("\" ( * - \"")).isEmpty()
        assertThat(expressions("  \u0000\n")).isEmpty()
    }

    @Test
    fun `should limit the number of words`() {
        assertThat(expressions((1..100).joinToString(" "))).hasSize(32)
    }

    private fun expressions(query: String) = SearchTerms.parse(query).terms.map { it.fulltextExpression }
}
