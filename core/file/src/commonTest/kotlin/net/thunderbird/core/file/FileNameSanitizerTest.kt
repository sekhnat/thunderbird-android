package net.thunderbird.core.file

import assertk.assertThat
import assertk.assertions.endsWith
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isNotEmpty
import kotlin.test.Test

class FileNameSanitizerTest {
    @Test
    fun `should keep ordinary names`() {
        val names =
            listOf("invoice.pdf", "Q1 report (final).xlsx", "r\u00E9sum\u00E9.doc", "\u4E2D\u6587.txt", "README")

        names.forEach { name ->
            assertThat(sanitizeFileName(name)).isEqualTo(name)
        }
    }

    @Test
    fun `should not allow paths and hidden files`() {
        assertThat(sanitizeFileName("../../DCIM/a.jpg")).isEqualTo("_._.._DCIM_a.jpg")
        assertThat(sanitizeFileName("C:\\temp\\a.exe")).isEqualTo("C__temp_a.exe")
        assertThat(sanitizeFileName(".nomedia")).isEqualTo("_nomedia")
    }

    @Test
    fun `should remove control characters and characters that change the direction of text`() {
        assertThat(sanitizeFileName("a\u0000b\nc.txt")).isEqualTo("abc.txt")
        assertThat(sanitizeFileName("photo\u202Egpj.apk")).isEqualTo("photogpj.apk")
    }

    @Test
    fun `should return an empty string if nothing is left`() {
        listOf("", "  ", "\u0000", "...", "..").forEach { name ->
            assertThat(sanitizeFileName(name)).isEqualTo("")
        }
    }

    @Test
    fun `should shorten long names but keep the extension`() {
        listOf("a".repeat(500), "\u4E2D".repeat(300), "\uD83D\uDE00".repeat(200), "a" + "\uD83D\uDE00".repeat(200))
            .forEach { longText ->
                val result = sanitizeFileName("$longText.pdf")

                assertThat(result).endsWith(".pdf")
                assertThat(result.encodeToByteArray().size).isLessThanOrEqualTo(200)
                assertThat(result.encodeToByteArray().decodeToString()).isEqualTo(result)
            }
        assertThat(sanitizeFileName("a." + "b".repeat(500))).isNotEmpty()
    }
}
