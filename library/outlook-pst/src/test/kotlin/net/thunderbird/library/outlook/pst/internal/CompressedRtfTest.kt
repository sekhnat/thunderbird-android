package net.thunderbird.library.outlook.pst.internal

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import net.thunderbird.library.outlook.pst.PstException
import org.junit.Test

class CompressedRtfTest {
    @Test
    fun `example of the specification should be decompressed`() {
        // Arrange
        val data = "2d0000002b0000004c5a4675f1c5c7a703000a007263706731323542320af32068656c090020627705b06c647d0a800fa0"

        // Act
        val result = CompressedRtf.decompress(data.hexToByteArray())

        // Assert
        assertThat(result.decodeToString()).isEqualTo("{\\rtf1\\ansi\\ansicpg1252\\pard hello world}\r\n")
    }

    @Test
    fun `reference to data that is written at the same time should be decompressed`() {
        // Arrange
        val data = "1a0000001c0000004c5a4675e2d44b51410004205758595a0d6e7d010eb0"

        // Act
        val result = CompressedRtf.decompress(data.hexToByteArray())

        // Assert
        assertThat(result.decodeToString()).isEqualTo("{\\rtf1 WXYZWXYZWXYZWXYZWXYZ}")
    }

    @Test
    fun `invalid data should be rejected`() {
        val data =
            listOf(
                "",
                "00",
                "2d0000002b0000004c5a4675f1c5c7a703",
                "2d0000002b00000000000000f1c5c7a7",
                "2d000000ffffff7f4c5a4675f1c5c7a703",
            )
        for (item in data) {
            assertFailure { CompressedRtf.decompress(item.hexToByteArray()) }.isInstanceOf<PstException.Damaged>()
        }
    }
}
