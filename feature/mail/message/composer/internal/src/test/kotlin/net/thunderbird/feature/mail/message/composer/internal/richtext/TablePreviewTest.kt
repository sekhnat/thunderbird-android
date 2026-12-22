package net.thunderbird.feature.mail.message.composer.internal.richtext

import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.SpannedString
import android.text.TextPaint
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isBetween
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TablePreviewTest {
    @Test
    fun `should shrink the widest columns to fit`() {
        assertThat(fitColumns(listOf(10, 200, 30, 400), maxWidth = 240)).containsExactly(10, 100, 30, 100)
        assertThat(fitColumns(listOf(10, 20), maxWidth = 240)).containsExactly(10, 20)
    }

    @Test
    fun `should show how many rows are hidden`() {
        // Arrange
        val hiddenRowCounts = mutableListOf<Int>()

        // Act
        createPreview(rowCount = 10) { hiddenRowCounts += it }
        val hiddenRowCountsOfShortTable = hiddenRowCounts.toList()
        createPreview(rowCount = 15) { hiddenRowCounts += it }

        // Assert
        assertThat(hiddenRowCountsOfShortTable).isEmpty()
        assertThat(hiddenRowCounts).containsExactly(5)
    }

    @Test
    fun `should not be wider than the available space`() {
        // Act
        val result = createPreview(rowCount = 3, text = "a long text that has to be cut off".repeat(20))

        // Assert
        assertThat(result.width).isBetween(1, 300)
        result.draw(Canvas(Bitmap.createBitmap(300, result.height, Bitmap.Config.ARGB_8888)), TextPaint())
    }

    @Test
    fun `should display cells that continue in hidden rows`() {
        // Arrange
        val cells = listOf(TableCell(SpannedString("a"), row = 9, column = 0, rowSpan = 5))

        // Act
        val result = TablePreview(Table(14, 1, cells), TextPaint(), maxWidth = 300) { "" }

        // Assert
        assertThat(result.maxWidth).isEqualTo(300)
        result.draw(Canvas(Bitmap.createBitmap(300, result.height, Bitmap.Config.ARGB_8888)), TextPaint())
    }

    private fun createPreview(rowCount: Int, text: String = "a", onMoreRows: (Int) -> Unit = {}): TablePreview {
        val cells = List(rowCount * 2) { TableCell(SpannedString(text), row = it / 2, column = it % 2) }
        return TablePreview(Table(rowCount, 2, cells), TextPaint(), maxWidth = 300) {
            onMoreRows(it)
            "more"
        }
    }
}
