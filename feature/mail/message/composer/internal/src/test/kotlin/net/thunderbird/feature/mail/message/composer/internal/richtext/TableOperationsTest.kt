package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.text.SpannedString
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fleeksoft.ksoup.Ksoup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TableOperationsTest {
    private val table =
        read("<table><tr><td>a</td><td>b</td></tr><tr><td>c</td><td style='text-align:right'>d</td></tr></table>")

    @Test
    fun `createTable should create empty cells with borders over the full width`() {
        // Act
        val result = createTable(rowCount = 2, columnCount = 3)

        // Assert
        assertThat(result.toText()).containsExactly("||", "||")
        assertThat(result.hasBorders).isTrue()
        assertThat(result.isFullWidth).isTrue()
    }

    @Test
    fun `rows should be added, deleted and moved`() {
        assertThat(table.insertRow(0).toText()).containsExactly("|", "a|b", "c|d")
        assertThat(table.insertRow(1).toText()).containsExactly("a|b", "|", "c|d")
        assertThat(table.insertRow(2).toText()).containsExactly("a|b", "c|d", "|")
        assertThat(table.deleteRow(0).toText()).containsExactly("c|d")
        assertThat(table.swapRows(0, 1).toText()).containsExactly("c|d", "a|b")
    }

    @Test
    fun `columns should be added, deleted and moved`() {
        assertThat(table.insertColumn(0).toText()).containsExactly("|a|b", "|c|d")
        assertThat(table.insertColumn(1).toText()).containsExactly("a||b", "c||d")
        assertThat(table.insertColumn(2).toText()).containsExactly("a|b|", "c|d|")
        assertThat(table.deleteColumn(1).toText()).containsExactly("a", "c")
        assertThat(table.swapColumns(1, 0).toText()).containsExactly("b|a", "d|c")
    }

    @Test
    fun `new rows and columns should look like the previous ones`() {
        assertThat(table.insertRow(2).cellAt(2, 1)?.alignment).isEqualTo(TextAlignment.RIGHT)
        assertThat(table.insertColumn(2).cellAt(1, 2)?.alignment).isEqualTo(TextAlignment.RIGHT)
        assertThat(table.insertColumn(0).cellAt(1, 0)?.alignment).isNull()
    }

    @Test
    fun `cells should be found by all positions they cover`() {
        // Arrange
        val table =
            read("<table><tr><td colspan='2'>a</td><td>b</td></tr><tr><td>c</td><td>d</td><td>e</td></tr></table>")

        // Act
        val result = table.changeCell(0, 1) { it.withContent(SpannedString("x")) }

        // Assert
        assertThat(result.cellAt(0, 0)?.content.toString()).isEqualTo("x")
        assertThat(table.hasMergedCells).isTrue()
        assertFailure { table.insertRow(0) }.isInstanceOf<IllegalStateException>()
    }

    @Test
    fun `text should be readable on shaded cells`() {
        // Arrange
        val cell = table.cells.first()

        // Act
        val shadedCell = cell.withFillColor(RgbColor.parse("#ffff00"))

        // Assert
        assertThat(shadedCell.textColor).isEqualTo(RgbColor.BLACK)
        assertThat(shadedCell.withFillColor(null)).isEqualTo(cell)
    }

    @Test
    fun `width and borders should not change when converting a table to HTML and back`() {
        listOf(
            """<table width="100%" style="border-collapse:collapse;width:100%"><tbody><tr>""" +
                """<td width="50%" style="border:1px solid #ccc;padding:2px 6px">a</td>""" +
                """<td width="50%" style="border:1px solid #ccc;padding:2px 6px"></td></tr></tbody></table>""",
            """<table style="border-collapse:collapse;border:none"><tbody><tr>""" +
                """<td style="padding:2px 6px">a</td></tr></tbody></table>""",
        ).forEach { html ->
            val converter = DefaultRichTextHtmlConverter()
            assertThat(converter.toHtml(converter.fromHtml(html)), name = html).isEqualTo(html)
        }
    }

    @Test
    fun `pasted tables should keep their width and always have borders`() {
        // Arrange
        val element = Ksoup.parseBodyFragment(
            "<table style='width:100%;border:none'><tr><td>a</td><td>b</td></tr></table>",
        )
            .getElementsByTag("table").first()!!

        // Act
        val result = TableHtmlReader(StyleSheet(), isPasting = true).read(element)!!

        // Assert
        assertThat(result.isFullWidth).isFalse()
        assertThat(result.hasBorders).isTrue()
    }

    private fun read(html: String): Table {
        val element = Ksoup.parseBodyFragment(html).getElementsByTag("table").first()!!
        return TableHtmlReader(StyleSheet(), isPasting = false).read(element)!!
    }

    private fun Table.toText(): List<String> = (0 until rowCount).map { row ->
        (0 until columnCount).joinToString("|") { cellAt(row, it)?.content.toString() }
    }
}
