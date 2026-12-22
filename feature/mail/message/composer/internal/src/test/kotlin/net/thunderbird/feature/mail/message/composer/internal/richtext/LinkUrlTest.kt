package net.thunderbird.feature.mail.message.composer.internal.richtext

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.Test

class LinkUrlTest {
    @Test
    fun `fromUserInput should complete and check the address`() {
        listOf(
            "https://domain.example/" to "https://domain.example/",
            " domain.example/path " to "https://domain.example/path",
            "domain.example:8080/path" to "https://domain.example:8080/path",
            "user@domain.example" to "mailto:user@domain.example",
            "tel:+123" to "tel:+123",
        ).forEach { (input, expected) ->
            assertThat(LinkUrl.fromUserInput(input), name = input).isEqualTo(expected)
        }
    }

    @Test
    fun `fromUserInput should reject unusable addresses`() {
        listOf("", "  ", "two words", "javascript:alert(1)", "file:///etc/hosts").forEach { input ->
            assertThat(LinkUrl.fromUserInput(input), name = input).isNull()
        }
    }

    @Test
    fun `findIn should not include punctuation after the address`() {
        // Act
        val result = LinkUrl.findIn("(see https://domain.example/a).")

        // Assert
        assertThat(result.single().url).isEqualTo("https://domain.example/a")
    }
}
