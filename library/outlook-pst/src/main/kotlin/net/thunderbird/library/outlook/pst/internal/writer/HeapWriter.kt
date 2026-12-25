package net.thunderbird.library.outlook.pst.internal.writer

private const val SIGNATURE = 0xEC
private const val HEADER_SIZE = 12
private const val ROOT_OFFSET = 4
private const val PAGE_HEADER_SIZE = 2

private const val FIRST_FILL_LEVELS_OFFSET = 8
private const val FIRST_FILL_LEVELS_COUNT = 8
private const val FILL_LEVELS_OFFSET = 2
private const val FILL_LEVELS_COUNT = 128
private const val FILL_LEVELS_SIZE = FILL_LEVELS_COUNT / 2
private const val FILL_LEVEL_BITS = 4

/** The minimum free space of a block for the fill levels from 0 to 14. A block with less space is full. */
@Suppress("MagicNumber")
private val FILL_LEVEL_LIMITS = intArrayOf(3584, 2560, 2048, 1792, 1536, 1280, 1024, 768, 512, 256, 128, 64, 32, 16, 8)

private const val ID_INDEX_SHIFT = 5
private const val ID_BLOCK_SHIFT = 16
private const val MAX_BLOCK_COUNT = 1 shl 16
private const val MAX_ITEM_COUNT = (1 shl 11) - 1

/** The size of the list of items without the offsets, and with a byte for the alignment. */
private const val ITEM_MAP_SIZE = 5

/** Values that are larger have to be stored in a separate node. */
internal const val MAX_HEAP_ITEM_SIZE = 3580

/**
 * Collects small pieces of data. See [MS-PST] section 2.3.1.
 *
 * Blocks are written as soon as they are full, except for a few of them that contain information about later blocks.
 *
 * @param clientSignature Identifies the kind of structure that uses the heap.
 */
internal class HeapWriter(database: NodeDatabaseWriter, private val clientSignature: Int) {
    private val data = DataWriter(database)
    private val content = ByteBuilder(HEADER_SIZE)
    private val offsets = ByteBuilder()
    private var itemCount = 0
    private var blockIndex = 0

    /** The blocks that contain fill levels, and the position of the block the first level belongs to. */
    private val reservedBlocks = mutableMapOf<Int, ByteArray>()
    private var lastFillLevelsBlock = 0

    /** Items of the first block that get their contents at the end. */
    private val patchOffsets = mutableMapOf<Int, Int>()
    private val patches = mutableMapOf<Int, ByteArray>()

    init {
        startBlock()
    }

    /**
     * Adds an item, and returns its ID.
     */
    fun add(item: ByteArray): Int {
        require(item.size in 1..MAX_HEAP_ITEM_SIZE)
        val usedSize = content.size + item.size + offsets.size + 2 * Short.SIZE_BYTES + ITEM_MAP_SIZE
        if (usedSize > MAX_BLOCK_DATA_SIZE || itemCount == MAX_ITEM_COUNT) {
            finishBlock()
            startBlock()
        }
        offsets.short(content.size)
        content.bytes(item)
        itemCount++
        return (blockIndex shl ID_BLOCK_SHIFT) or (itemCount shl ID_INDEX_SHIFT)
    }

    /**
     * Adds an item to the first block that gets its contents later.
     */
    fun reserve(size: Int): Int {
        check(blockIndex == 0)
        val offset = content.size
        return add(ByteArray(size)).also { id -> patchOffsets[id] = offset }
    }

    fun setReserved(id: Int, item: ByteArray) {
        patches[patchOffsets.getValue(id)] = item
    }

    /**
     * Writes the remaining contents.
     *
     * @param rootId The item containing the information about the structure that uses the heap.
     * @return The ID of the block containing the data.
     */
    fun finish(rootId: Int): Long {
        finishBlock()
        reservedBlocks.forEach { (index, block) ->
            if (index == 0) {
                block.setInt(ROOT_OFFSET, rootId)
                patches.forEach { (offset, item) -> item.copyInto(block, offset) }
            }
            data.writeReservedBlock(index, block)
        }
        return data.finish()
    }

    private fun startBlock() {
        content.clear()
        offsets.clear()
        itemCount = 0
        val headerSize = when {
            blockIndex == 0 -> HEADER_SIZE
            hasFillLevels(blockIndex) -> PAGE_HEADER_SIZE + FILL_LEVELS_SIZE
            else -> PAGE_HEADER_SIZE
        }
        content.padTo(headerSize)
    }

    private fun finishBlock() {
        offsets.short(content.size)
        val mapOffset = (content.size + 1) / 2 * 2
        content.padTo(mapOffset)
            .short(itemCount)
            .short(0)
            .bytes(offsets.array, offsets.size)
        val block = content.toByteArray()
        block.setShort(0, mapOffset)
        if (blockIndex == 0) {
            block[2] = SIGNATURE.toByte()
            block[2 + 1] = clientSignature.toByte()
        }

        if (blockIndex == 0 || hasFillLevels(blockIndex)) {
            data.reserveBlock(block.size)
            reservedBlocks[blockIndex] = block
            lastFillLevelsBlock = blockIndex
        } else {
            data.addBlock(block)
        }
        setFillLevel(freeSpace = MAX_BLOCK_DATA_SIZE - block.size)
        blockIndex++
        require(blockIndex < MAX_BLOCK_COUNT) { "Too many items" }
    }

    private fun setFillLevel(freeSpace: Int) {
        val level = FILL_LEVEL_LIMITS.indexOfFirst { freeSpace >= it }
            .let { if (it == -1) FILL_LEVEL_LIMITS.size else it }
        val index = blockIndex - lastFillLevelsBlock
        val offset = (if (lastFillLevelsBlock == 0) FIRST_FILL_LEVELS_OFFSET else FILL_LEVELS_OFFSET) + index / 2
        val block = reservedBlocks.getValue(lastFillLevelsBlock)
        block[offset] = (block[offset].toInt() or (level shl (index % 2 * FILL_LEVEL_BITS))).toByte()
    }

    private fun hasFillLevels(blockIndex: Int): Boolean {
        return blockIndex % FILL_LEVELS_COUNT == FIRST_FILL_LEVELS_COUNT
    }
}

private const val TREE_SIGNATURE = 0xB5
internal const val HEAP_TREE_HEADER_SIZE = 8

/**
 * Writes a list of sorted records to a heap. See [MS-PST] section 2.3.2.
 */
internal class HeapTreeWriter(private val heap: HeapWriter, private val keySize: Int, private val valueSize: Int) {
    private val leaves = ItemListWriter(keySize + valueSize)

    fun add(record: ByteArray) = leaves.add(record)

    /**
     * Returns the header of the tree.
     */
    fun finish(): ByteArray {
        var items = leaves.finish()
        var level = 0
        while (items.size > 1) {
            level++
            val writer = ItemListWriter(keySize + Int.SIZE_BYTES)
            items.forEach { (key, itemId) -> writer.add(buildBytes { bytes(key).int(itemId) }) }
            items = writer.finish()
        }
        return buildBytes {
            byte(TREE_SIGNATURE)
            byte(keySize)
            byte(valueSize)
            byte(level)
            int(items.singleOrNull()?.second ?: 0)
        }
    }

    /**
     * Creates items containing as many records as possible.
     */
    private inner class ItemListWriter(recordSize: Int) {
        private val maxSize = MAX_HEAP_ITEM_SIZE / recordSize * recordSize
        private val records = ByteBuilder()
        private val items = mutableListOf<Pair<ByteArray, Int>>()

        fun add(record: ByteArray) {
            if (records.size == maxSize) flush()
            records.bytes(record)
        }

        /** Returns the first key and the ID of each item. */
        fun finish(): List<Pair<ByteArray, Int>> {
            if (records.size > 0) flush()
            return items
        }

        private fun flush() {
            items += records.array.copyOf(keySize) to heap.add(records.toByteArray())
            records.clear()
        }
    }
}
