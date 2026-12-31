package net.thunderbird.feature.mail.addresslist.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test
import net.thunderbird.feature.mail.addresslist.KnownAddress

private const val CSV_START = "\uFEFFName,Email\r\n"

class AddressExportFormatTest {
    @Test
    fun `CSV should contain a line for each address`() {
        // Arrange
        val addresses = listOf(
            KnownAddress("emile@domain.example", "Émile Durand"),
            KnownAddress("bob@domain.example"),
        )

        // Act
        val result = AddressExportFormat.CSV.format(addresses)

        // Assert
        assertThat(result).isEqualTo(
            CSV_START +
                "\"Émile Durand\",\"emile@domain.example\"\r\n" +
                "\"\",\"bob@domain.example\"\r\n",
        )
    }

    @Test
    fun `CSV should keep separators, quotes and line breaks inside of a value`() {
        // Act
        val result = AddressExportFormat.CSV.format(
            listOf(KnownAddress("alice@domain.example", "Smith, Alice \"Al\"\nSales")),
        )

        // Assert
        assertThat(result).isEqualTo(
            CSV_START + "\"Smith, Alice \"\"Al\"\"\nSales\",\"alice@domain.example\"\r\n",
        )
    }

    @Test
    fun `CSV should not contain formulas`() {
        // Arrange
        val names = listOf("=1+1", "+1", "-1", "@SUM(1)", "A=1")

        // Act
        val result = AddressExportFormat.CSV.format(
            names.map { KnownAddress("a@domain.example", it) } + KnownAddress("=1+1@domain.example"),
        )

        // Assert
        assertThat(result).isEqualTo(
            CSV_START +
                "\"'=1+1\",\"a@domain.example\"\r\n" +
                "\"'+1\",\"a@domain.example\"\r\n" +
                "\"'-1\",\"a@domain.example\"\r\n" +
                "\"'@SUM(1)\",\"a@domain.example\"\r\n" +
                "\"A=1\",\"a@domain.example\"\r\n" +
                "\"\",\"'=1+1@domain.example\"\r\n",
        )
    }

    @Test
    fun `CSV should only contain the header if there are no addresses`() {
        assertThat(AddressExportFormat.CSV.format(emptyList())).isEqualTo(CSV_START)
    }

    @Test
    fun `vCard should contain a contact for each address`() {
        // Arrange
        val addresses = listOf(
            KnownAddress("emile@domain.example", "Émile Durand"),
            KnownAddress("=bob@domain.example"),
        )

        // Act
        val result = AddressExportFormat.VCARD.format(addresses)

        // Assert
        assertThat(result).isEqualTo(
            listOf(
                "BEGIN:VCARD",
                "VERSION:3.0",
                "N:;Émile Durand;;;",
                "FN:Émile Durand",
                "EMAIL;TYPE=INTERNET:emile@domain.example",
                "END:VCARD",
                "BEGIN:VCARD",
                "VERSION:3.0",
                "N:;=bob@domain.example;;;",
                "FN:=bob@domain.example",
                "EMAIL;TYPE=INTERNET:=bob@domain.example",
                "END:VCARD",
                "",
            ).joinToString("\r\n"),
        )
    }

    @Test
    fun `vCard should escape special characters`() {
        // Act
        val result = AddressExportFormat.VCARD.format(
            listOf(KnownAddress("alice@domain.example", "Smith, Alice; \\ Sales\r\nEMAIL:other@domain.example")),
        )

        // Assert
        val name = "Smith\\, Alice\\; \\\\ Sales\\nEMAIL:other@domain.example"
        assertThat(result.split("\r\n")[2]).isEqualTo("N:;$name;;;")
        assertThat(result.split("\r\n")[3]).isEqualTo("FN:$name")
        assertThat(result.split("\r\n").size).isEqualTo(7)
    }

    @Test
    fun `vCard should be empty if there are no addresses`() {
        assertThat(AddressExportFormat.VCARD.format(emptyList())).isEmpty()
    }
}
