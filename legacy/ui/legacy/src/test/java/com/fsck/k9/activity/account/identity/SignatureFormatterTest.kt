package com.fsck.k9.activity.account.identity

import android.text.Spanned
import android.text.SpannedString
import assertk.assertThat
import assertk.assertions.isEqualTo
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.RichTextHtmlConverter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SignatureFormatterTest {
    private val testSubject = SignatureFormatter(FakeRichTextHtmlConverter())

    @Test
    fun `should use the formatted editor for supported HTML`() {
        assertThat(testSubject.selectEditMode("<b>a</b>", isHtml = true, preferHtmlSource = false))
            .isEqualTo(SignatureEditMode.FORMATTED)
    }

    @Test
    fun `should use the HTML source for unsupported HTML`() {
        assertThat(testSubject.selectEditMode("<table></table>", isHtml = true, preferHtmlSource = false))
            .isEqualTo(SignatureEditMode.HTML_SOURCE)
    }

    @Test
    fun `should use the HTML source when the user prefers it`() {
        assertThat(testSubject.selectEditMode("<b>a</b>", isHtml = true, preferHtmlSource = true))
            .isEqualTo(SignatureEditMode.HTML_SOURCE)
    }

    @Test
    fun `should use plain text when the signature is not HTML`() {
        assertThat(testSubject.selectEditMode("a", isHtml = false, preferHtmlSource = true))
            .isEqualTo(SignatureEditMode.PLAIN_TEXT)
    }

    @Test
    fun `convertToHtml should convert plain text`() {
        listOf("Alice\nExample Inc.", "Alice <alice@example.com>", "1 < 2 > 0").forEach { text ->
            assertThat(testSubject.convertToHtml(text), name = text).isEqualTo("html($text)")
        }
    }

    @Test
    fun `convertToHtml should keep HTML`() {
        listOf(
            "<b>Alice</b>",
            "Alice<br/>Example Inc.",
            """<a href="https://domain.example/">x</a>""",
        ).forEach { html ->
            assertThat(testSubject.convertToHtml(html), name = html).isEqualTo(html)
        }
    }

    @Test
    fun `convertToPlainText should only convert supported HTML`() {
        assertThat(testSubject.convertToPlainText("<b>a</b>")).isEqualTo("text(<b>a</b>)")
        assertThat(testSubject.convertToPlainText("<table></table>")).isEqualTo("<table></table>")
    }
}

internal class FakeRichTextHtmlConverter : RichTextHtmlConverter {
    override fun toHtml(text: CharSequence, defaultStyle: DefaultTextStyle): String = "html($text)"
    override fun toPlainText(text: CharSequence): String = "text($text)"
    override fun fromHtml(html: String, defaultStyle: DefaultTextStyle): Spanned = SpannedString(html)
    override fun hasFormatting(text: CharSequence): Boolean = false
    override fun isFullySupported(html: String): Boolean = "<table" !in html
}
