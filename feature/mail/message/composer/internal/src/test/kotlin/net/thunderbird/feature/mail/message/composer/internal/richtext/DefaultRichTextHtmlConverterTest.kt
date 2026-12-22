package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.SpannableStringBuilder
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DefaultRichTextHtmlConverterTest {
    private val testSubject = DefaultRichTextHtmlConverter()

    @Test
    fun `toHtml should write inline styles`() {
        // Arrange
        val text = SpannableStringBuilder("one two three")
        text.setStyle(InlineStyle.BOLD, 0, 7, isEnabled = true)
        text.setStyle(InlineStyle.ITALIC, 4, 13, isEnabled = true)

        // Act
        val result = testSubject.toHtml(text)

        // Assert
        assertThat(result).isEqualTo("""<div dir="auto"><b>one <i>two</i></b><i> three</i></div>""")
    }

    @Test
    fun `toHtml should write lists and quotes`() {
        // Arrange
        val text = SpannableStringBuilder("intro\na\nb\nc\nquoted")
        text.setBlockStyle(TextRange(6, 9), BlockStyle.BULLETED_LIST)
        text.setBlockStyle(TextRange(10, 11), BlockStyle.NUMBERED_LIST)
        text.setBlockStyle(TextRange(12, 18), BlockStyle.QUOTE)

        // Act
        val result = testSubject.toHtml(text)

        // Assert
        assertThat(result).isEqualTo(
            """<div dir="auto">intro</div><ul dir="auto"><li>a</li><li>b</li></ul><ol dir="auto"><li>c</li></ol>""" +
                """<blockquote dir="auto" style="$QUOTE_CSS">quoted</blockquote>""",
        )
    }

    @Test
    fun `toHtml should escape text`() {
        // Act
        val result = testSubject.toHtml("<script>alert(1)</script> & more")

        // Assert
        assertThat(result)
            .isEqualTo("""<div dir="auto">&lt;script&gt;alert(1)&lt;/script&gt; &amp; more</div>""")
    }

    @Test
    fun `toHtml should link web addresses in plain text`() {
        // Act
        val result = testSubject.toHtml("See <https://domain.example/a?b=1&c=2>.")

        // Assert
        assertThat(result).isEqualTo(
            """<div dir="auto">See &lt;<a href="https://domain.example/a?b=1&amp;c=2">""" +
                """https://domain.example/a?b=1&amp;c=2</a>&gt;.</div>""",
        )
    }

    @Test
    fun `toHtml should drop unsafe links`() {
        // Arrange
        val text = SpannableStringBuilder("click")
        text.setLink(0, 5, "javascript:alert(1)")

        // Act
        val result = testSubject.toHtml(text)

        // Assert
        assertThat(result).isEqualTo("""<div dir="auto">click</div>""")
    }

    @Test
    fun `toHtml should not let a link target break out of its attribute`() {
        // Arrange
        val text = SpannableStringBuilder("click")
        text.setLink(0, 5, """https://domain.example/"onclick="alert(1)""")

        // Act
        val result = testSubject.fromHtml(testSubject.toHtml(text))

        // Assert
        assertThat(result.links(0, 5).single().url).isEqualTo("""https://domain.example/"onclick="alert(1)""")
    }

    @Test
    fun `formatting should survive a round trip`() {
        listOf(
            "plain",
            "one\ntwo",
            "one\n\ntwo\n",
            "\nstarts and ends with an empty line\n",
            "  indented  text",
        ).forEach { text ->
            assertThat(testSubject.fromHtml(testSubject.toHtml(text)).toString(), name = text).isEqualTo(text)
        }
    }

    @Test
    fun `HTML should not change in a round trip`() {
        listOf(
            """<div dir="auto">a <b>b <i>c</i></b> <u>d</u><s>e</s></div>""",
            """<div dir="auto"><a href="https://domain.example/"><b>bold</b> link</a></div>""",
            """<div dir="auto">a<br><br></div><ul dir="auto"><li>b</li><li></li></ul><div dir="auto">c</div>""",
            """<ol dir="auto"><li><b>a</b></li><li>b</li></ol>""",
            """<blockquote dir="auto" style="$QUOTE_CSS">a<br>b</blockquote><div dir="auto"><br></div>""",
        ).forEach { html ->
            assertThat(testSubject.toHtml(testSubject.fromHtml(html)), name = html).isEqualTo(html)
        }
    }

    @Test
    fun `fromHtml should ignore scripts and unsupported formatting`() {
        // Act
        val result = testSubject.fromHtml(
            """<p style="color:red" onclick="alert(1)">Hello <span>world</span></p><script>alert(1)</script>""" +
                """<a href="javascript:alert(1)">link</a><img src="https://domain.example/tracker.png">""",
        )

        // Assert
        assertThat(result.toString()).isEqualTo("Hello world\nlink")
        assertThat(testSubject.hasFormatting(result)).isFalse()
    }

    @Test
    fun `fromHtml should collapse whitespace`() {
        // Act
        val result = testSubject.fromHtml("<div>\n  one\n  <b> two </b>\n</div>\n<div> three</div>")

        // Assert
        assertThat(result.toString()).isEqualTo("one two\nthree")
    }

    @Test
    fun `fromHtml should keep block elements in a list item on one line`() {
        // Act
        val result = testSubject.fromHtml("<ul><li><div>one</div></li><li>two</li></ul>")

        // Assert
        assertThat(result.toString()).isEqualTo("one\ntwo")
        assertThat(result.blockStyleAt(0)).isEqualTo(BlockStyle.BULLETED_LIST)
    }

    @Test
    fun `toPlainText should use markers for formatting that would be lost`() {
        // Arrange
        val text = testSubject.fromHtml(
            """<div>See <a href="https://domain.example/">this <b>page</b></a> or """ +
                """<a href="mailto:a@domain.example">a@domain.example</a></div>""" +
                "<ul><li>a</li></ul><ol><li>b</li><li>c</li></ol><blockquote>d</blockquote>",
        )

        // Act
        val result = testSubject.toPlainText(text)

        // Assert
        assertThat(result).isEqualTo(
            "See this page <https://domain.example/> or a@domain.example\n* a\n1. b\n2. c\n> d",
        )
    }

    @Test
    fun `text without content should result in empty HTML`() {
        assertThat(testSubject.toHtml("")).isEmpty()
        assertThat(testSubject.fromHtml("").toString()).isEmpty()
    }

    @Test
    fun `hasFormatting should be false for plain text`() {
        assertThat(testSubject.hasFormatting(SpannableStringBuilder("text https://domain.example/"))).isFalse()
    }

    @Test
    fun `isFullySupported should accept what the converter writes`() {
        // Arrange
        val html = """<div dir="auto">a <b>b</b> <a href="https://domain.example/">c</a><br></div>""" +
            """<ul dir="auto"><li>d</li></ul><blockquote dir="auto" style="$QUOTE_CSS">e</blockquote>"""

        // Assert
        assertThat(testSubject.isFullySupported(html)).isTrue()
        assertThat(testSubject.isFullySupported("")).isTrue()
    }

    @Test
    fun `isFullySupported should reject everything that would be lost`() {
        listOf(
            """<table><tr><td>a</td></tr></table>""",
            """<img src="https://domain.example/logo.png">""",
            """<div style="color:red">a</div>""",
            """<span class="name">a</span>""",
            """<p>a</p>""",
            """<ul><li>a<ul><li>b</li></ul></li></ul>""",
            """<ol start="3"><li>a</li></ol>""",
            """<a href="javascript:alert(1)">a</a>""",
            """<div>a</div><script>alert(1)</script>""",
        ).forEach { html ->
            assertThat(testSubject.isFullySupported(html), name = html).isFalse()
        }
    }

    @Test
    fun `tables should be converted to HTML and back`() {
        // Arrange
        val html = """<div dir="auto">a</div><table style="border-collapse:collapse"><tbody><tr>""" +
            """<td colspan="2" style="border:1px solid #ccc;padding:2px 6px;text-align:center"><b>b</b></td>""" +
            "</tr><tr>" +
            """<td style="border:1px solid #ccc;padding:2px 6px">c</td>""" +
            """<td style="border:1px solid #ccc;padding:2px 6px;color:#000000;background-color:#ffff00">d</td>""" +
            """</tr></tbody></table><div dir="auto">e</div>"""

        // Act
        val text = testSubject.fromHtml(html)

        // Assert
        assertThat(testSubject.toHtml(text)).isEqualTo(html)
        assertThat(testSubject.toPlainText(text)).isEqualTo("a\nb\nc\td\ne")
        assertThat(testSubject.hasFormatting(text)).isTrue()
        assertThat(testSubject.isFullySupported(html)).isFalse()
    }
}
