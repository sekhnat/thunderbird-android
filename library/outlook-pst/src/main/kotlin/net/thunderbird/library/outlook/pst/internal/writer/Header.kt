package net.thunderbird.library.outlook.pst.internal.writer

import net.thunderbird.library.outlook.pst.internal.BlockEncoding

private const val MAGIC = 0x4E444221
private const val MAGIC_CLIENT = 0x4D53
private const val VERSION_UNICODE = 23
private const val VERSION_CLIENT = 19
private const val PLATFORM = 1
private const val SENTINEL = 0x80
private const val ALLOCATION_MAPS_VALID = 2

/** The parts of these maps that are contained in the header. They are no longer used, but have to exist. */
private const val UNUSED_MAPS_SIZE = 2 * 128

private const val CHECKSUM_START = 8
private const val PARTIAL_CHECKSUM_OFFSET = 4
private const val PARTIAL_CHECKSUM_LENGTH = 471
private const val FULL_CHECKSUM_OFFSET = 524
private const val FULL_CHECKSUM_LENGTH = 516
private const val HEADER_SIZE = 564

/**
 * @property lastIndexes The last index that was used for each type of nodes.
 * @property lastMapPosition The position of the last map of the used space.
 */
internal class HeaderContent(
    val nextBlockId: Long,
    val nextPageId: Long,
    val lastIndexes: IntArray,
    val fileSize: Long,
    val lastMapPosition: Long,
    val freeSpace: Long,
    val nodeTree: PageReference,
    val blockTree: PageReference,
)

/**
 * See [MS-PST] section 2.2.2.6.
 */
internal fun createHeader(content: HeaderContent): ByteArray {
    val header = ByteBuilder(HEADER_SIZE)
        .int(MAGIC)
        .int(0) // Partial checksum
        .short(MAGIC_CLIENT)
        .short(VERSION_UNICODE)
        .short(VERSION_CLIENT)
        .byte(PLATFORM)
        .byte(PLATFORM)
        .int(0)
        .int(0)
        .long(0)
        .long(content.nextPageId)
        .int(1) // Changes each time the header is written
    content.lastIndexes.forEach(header::int)
    header.long(0)
        .int(0)
        .long(content.fileSize)
        .long(content.lastMapPosition)
        .long(content.freeSpace)
        .long(0)
        .long(content.nodeTree.id)
        .long(content.nodeTree.position)
        .long(content.blockTree.id)
        .long(content.blockTree.position)
        .int(ALLOCATION_MAPS_VALID)
        .int(0)
        .bytes(ByteArray(UNUSED_MAPS_SIZE) { -1 })
        .byte(SENTINEL)
        .byte(BlockEncoding.PERMUTE.id)
        .short(0)
        .long(content.nextBlockId)
        .padTo(HEADER_SIZE)
    return header.toByteArray().also { array ->
        array.setInt(
            PARTIAL_CHECKSUM_OFFSET,
            calculateChecksum(array, CHECKSUM_START, PARTIAL_CHECKSUM_LENGTH),
        )
        array.setInt(FULL_CHECKSUM_OFFSET, calculateChecksum(array, CHECKSUM_START, FULL_CHECKSUM_LENGTH))
    }
}
