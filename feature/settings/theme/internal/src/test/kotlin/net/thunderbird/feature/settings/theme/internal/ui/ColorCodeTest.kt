package net.thunderbird.feature.settings.theme.internal.ui

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test

class ColorCodeTest {
    @Test
    fun `should read codes with and without a hash sign`() {
        assertThat(parseColorCode("#1373D9")).isEqualTo(0xFF1373D9.toInt())
        assertThat(parseColorCode(" 1373d9 ")).isEqualTo(0xFF1373D9.toInt())
    }

    @Test
    fun `should reject anything else`() {
        listOf("", "#", "#123", "#1373D", "#1373D9F", "#GG0000", "red").forEach { colorCode ->
            assertThat(parseColorCode(colorCode)).isNull()
        }
    }

    @Test
    fun `should format colors as code`() {
        assertThat(formatColorCode(0xFF00897B.toInt())).isEqualTo("#00897B")
    }
}
