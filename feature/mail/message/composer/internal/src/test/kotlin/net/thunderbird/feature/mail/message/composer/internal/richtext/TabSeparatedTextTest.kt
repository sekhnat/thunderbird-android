package net.thunderbird.feature.mail.message.composer.internal.richtext

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TabSeparatedTextTest {
    @Test
    fun `should read rows and columns`() {
        assertThat(parse("a\t\tb\r\nc\td\t\r\n")).isNotNull().containsExactly("a", "", "b", "c", "d", "")
    }

    @Test
    fun `should remove the padding of number formats`() {
        assertThat(parse("a\t Rs1 \r\nb\t Rs- \r\n")).isNotNull().containsExactly("a", "Rs1", "b", "Rs-")
    }

    @Test
    fun `should read quoted values with line breaks`() {
        assertThat(parse("\"a\n\"\"b\"\"\"\tc\n\"d\"\te")).isNotNull().containsExactly("a\n\"b\"", "c", "\"d\"", "e")
    }

    @Test
    fun `should not read other text as table`() {
        assertThat(parse("no tabs\nat all")).isNull()
        assertThat(parse("one\tline")).isNull()
        assertThat(parse("a\tb\nc")).isNull()
        assertThat(parse("\tindented\n\tlines")).isNull()
        assertThat(parse("\"unclosed\tquote\nb\tc")).isNotNull().containsExactly("\"unclosed", "quote", "b", "c")
    }

    @Test
    fun `should read long quoted values`() {
        // Arrange
        val value = "a\n\"".repeat(50_000)

        // Act
        val result = parse("\"${value.replace("\"", "\"\"")}\"\tb\nc\td")

        // Assert
        assertThat(result).isNotNull().containsExactly(value, "b", "c", "d")
    }

    private fun parse(text: String): List<String>? = TabSeparatedText.parse(text)?.cells?.map { it.content.toString() }
}
