package net.thunderbird.library.outlook.pst.internal

import net.thunderbird.library.outlook.pst.PstSource

private const val BLOCK_TREE_PAGE_TYPE = 0x80
private const val BLOCK_ALIGNMENT = 64
private const val BLOCK_CACHE_SIZE = 64

private const val RESERVED_FLAG = 1L
private const val INTERNAL_FLAG = 2L

/**
 * Reads blocks. See [MS-PST] section 2.2.2.8.
 */
internal class BlockReader(private val source: PstSource, private val header: PstHeader) {
    private val format = header.format
    private val tree = BTree(source, format, BLOCK_TREE_PAGE_TYPE, header.blockTreePosition)
    private val blocks = LruCache<Long, Bytes>(BLOCK_CACHE_SIZE)

    val fileSize: Long get() = source.size

    /**
     * Whether the block contains references to other blocks.
     */
    fun isInternal(id: Long): Boolean = id and INTERNAL_FLAG != 0L

    fun read(id: Long): Bytes {
        val normalizedId = normalize(id)
        return blocks.getOrPut(normalizedId) { load(normalizedId) }
    }

    private fun load(id: Long): Bytes {
        val entry = tree.find(id) ?: damaged("Block doesn't exist")
        val position = format.readId(entry, format.idSize)
        val dataSize = entry.uShort(2 * format.idSize)
        val blockSize = alignToBlockSize(dataSize + format.trailerSize)
        checkData(position in 0..source.size - blockSize) { "Block is outside of the file" }

        val buffer = ByteArray(blockSize)
        checkData(source.read(position, buffer, blockSize) == blockSize) { "Block is incomplete" }
        // The trailer shows whether this is really the expected block.
        val trailerIdPosition = blockSize - format.trailerSize + format.trailerIdOffset
        checkData(normalize(format.readId(Bytes(buffer), trailerIdPosition)) == id) { "Block has an unexpected ID" }

        if (!isInternal(id)) header.encoding.decode(buffer, dataSize, id)
        return Bytes(buffer, start = 0, dataSize)
    }

    private fun normalize(id: Long): Long = id and RESERVED_FLAG.inv()

    private fun alignToBlockSize(size: Int): Int = (size + BLOCK_ALIGNMENT - 1) / BLOCK_ALIGNMENT * BLOCK_ALIGNMENT
}
