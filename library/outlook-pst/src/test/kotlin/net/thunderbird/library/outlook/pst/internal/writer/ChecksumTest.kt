package net.thunderbird.library.outlook.pst.internal.writer

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.Test

/**
 * Uses the examples from [MS-PST] section 3.
 */
class ChecksumTest {
    @Test
    fun `checksum and signature of a block`() {
        val block = buildBytes {
            int(0x00010002)
            int(0)
            long(0x817F)
            long(0x1380)
            long(0)
        }

        assertThat(calculateChecksum(block, offset = 0, block.size)).isEqualTo(0xD9D45E50.toInt())
        assertThat(calculateSignature(position = 0x594D80, id = 0x1386)).isEqualTo(0x5E5F)
    }

    @Test
    fun `checksum and signature of a page`() {
        val entries = listOf(
            Triple(0x21L, 0x205L, 0x7E00L),
            Triple(0x60FL, 0x141L, 0x7000L),
            Triple(0x8022L, 0xFDL, 0x8400L),
        )
        val page = ByteBuilder().apply {
            entries.forEach { (key, id, position) -> long(key).long(id).long(position) }
            padTo(488)
            int(0x01181403)
            int(0)
        }.toByteArray()

        assertThat(calculateChecksum(page, offset = 0, page.size)).isEqualTo(0x02E8B164)
        assertThat(calculateSignature(position = 0x8200, id = 0x206)).isEqualTo(0x8006)
    }

    @Test
    fun `checksums of the header`() {
        val header = createHeader(
            HeaderContent(
                nextBlockId = 0x1434,
                nextPageId = 0x254,
                lastIndexes = IntArray(32) { 0x400 },
                fileSize = 0x9F2400,
                lastMapPosition = 0x9B4400,
                freeSpace = 0x12F240,
                nodeTree = PageReference(id = 0x24B, position = 0x905200),
                blockTree = PageReference(id = 0x253, position = 0x900A00),
            ),
        )
        // Values of the example that are different in new files.
        header.setInt(0x10, 0x75C)
        header.setInt(0x14, 0x0B997BD0)
        header.setLong(0x18, 0x100000004)
        header.setInt(0x28, 0x45)
        mapOf(2 to 0x404, 3 to 0x4000, 4 to 0x10002, 5 to 0x404, 8 to 0x8000, 13 to 0x404, 14 to 0x404, 15 to 0x404)
            .plus(31 to 0x40F)
            .forEach { (type, index) -> header.setInt(0x2C + type * 4, index) }

        assertThat(calculateChecksum(header, offset = 8, length = 471)).isEqualTo(0x379AA90E)
        assertThat(calculateChecksum(header, offset = 8, length = 516)).isEqualTo(0x1FD283D6)
    }
}
