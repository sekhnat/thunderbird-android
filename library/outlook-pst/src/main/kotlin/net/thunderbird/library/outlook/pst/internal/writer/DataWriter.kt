package net.thunderbird.library.outlook.pst.internal.writer

private const val DATA_TREE_TYPE = 1
private const val SUBNODES_TYPE = 2
private const val BLOCK_HEADER_SIZE = 8
private const val MAX_IDS_PER_BLOCK = (MAX_BLOCK_DATA_SIZE - BLOCK_HEADER_SIZE) / Long.SIZE_BYTES
private const val SUBNODE_ENTRY_SIZE = 24
private const val SUBNODE_INDEX_ENTRY_SIZE = 16

/**
 * Writes the data of a node, which can consist of multiple blocks. See [MS-PST] section 2.2.2.8.3.2.
 */
internal class DataWriter(private val database: NodeDatabaseWriter) {
    private val blocks = DataBlocks()

    /** The number of bytes that were added. */
    var size = 0L
        private set

    /**
     * Adds the next block.
     */
    fun addBlock(data: ByteArray, length: Int = data.size) {
        addBlock(database.writeBlock(data, length), length)
    }

    /** Adds the ID of a block that will be written later. */
    fun reserveBlock(length: Int): Int {
        addBlock(id = 0, length)
        return blocks.count - 1
    }

    fun writeReservedBlock(index: Int, data: ByteArray) {
        blocks.ids[index] = database.writeBlock(data)
    }

    private fun addBlock(id: Long, length: Int) {
        blocks.add(id, length.toLong())
        size += length
    }

    /**
     * Returns the ID of the block that contains the data, or refers to all other blocks.
     */
    fun finish(): Long {
        var currentBlocks = blocks
        var level = 0
        while (currentBlocks.count > 1) {
            level++
            require(level <= 2) { "Data is too large" }
            currentBlocks = writeIndex(currentBlocks, level)
        }
        return if (currentBlocks.count == 0) 0 else currentBlocks.ids[0]
    }

    private fun writeIndex(children: DataBlocks, level: Int): DataBlocks {
        val result = DataBlocks()
        for (start in 0 until children.count step MAX_IDS_PER_BLOCK) {
            val indices = start until minOf(start + MAX_IDS_PER_BLOCK, children.count)
            // Not all blocks have the maximum size.
            val dataSize = indices.sumOf { children.sizes[it] }
            val block = ByteBuilder(MAX_BLOCK_DATA_SIZE)
                .byte(DATA_TREE_TYPE)
                .byte(level)
                .short(indices.count())
                .int(dataSize.toInt())
            indices.forEach { block.long(children.ids[it]) }
            result.add(database.writeBlock(block.array, block.size, isInternal = true), dataSize)
        }
        return result
    }

    /** The IDs of blocks, and the number of bytes that are stored in them or in the blocks they refer to. */
    private class DataBlocks {
        val ids = LongList()
        val sizes = LongList()
        val count: Int get() = ids.size

        fun add(id: Long, size: Long) {
            ids.add(id)
            sizes.add(size)
        }
    }
}

/**
 * Writes the list of the subnodes of a node, and returns the ID of its block. See [MS-PST] section 2.2.2.8.3.3.
 */
internal fun NodeDatabaseWriter.writeSubnodes(subnodes: Map<Int, NodeContent>): Long {
    if (subnodes.isEmpty()) return 0

    val leaves = subnodes.toSortedMap().toList()
        .chunked((MAX_BLOCK_DATA_SIZE - BLOCK_HEADER_SIZE) / SUBNODE_ENTRY_SIZE)
        .map { entries ->
            val blockId = writeSubnodeBlock(level = 0, entries.size) {
                entries.forEach { (id, content) -> long(id.toLong()).long(content.dataId).long(content.subnodesId) }
            }
            entries.first().first to blockId
        }
    require(leaves.size <= (MAX_BLOCK_DATA_SIZE - BLOCK_HEADER_SIZE) / SUBNODE_INDEX_ENTRY_SIZE) { "Too many subnodes" }
    return leaves.singleOrNull()?.second ?: writeSubnodeBlock(level = 1, leaves.size) {
        leaves.forEach { (id, blockId) -> long(id.toLong()).long(blockId) }
    }
}

private inline fun NodeDatabaseWriter.writeSubnodeBlock(
    level: Int,
    count: Int,
    writeEntries: ByteBuilder.() -> Unit,
): Long {
    val block = ByteBuilder()
        .byte(SUBNODES_TYPE)
        .byte(level)
        .short(count)
        .int(0)
        .apply(writeEntries)
    return writeBlock(block.array, block.size, isInternal = true)
}
