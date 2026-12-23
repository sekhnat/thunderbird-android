package net.thunderbird.library.outlook.pst.internal

private const val SIGNATURE = 0xB5
private const val KEY_SIZE_OFFSET = 1
private const val VALUE_SIZE_OFFSET = 2
private const val LEVEL_OFFSET = 3
private const val ROOT_OFFSET = 4
private const val MAX_LEVEL = 8
private const val ID_SIZE = 4

/**
 * A B-tree stored in a heap. See [MS-PST] section 2.3.2.
 */
internal class HeapTree(private val heap: Heap, headerId: Int, private val keySize: Int, minValueSize: Int) {
    private val valueSize: Int
    private val level: Int
    private val rootId: Int
    private var remainingRecords = heap.size / keySize

    init {
        val header = heap.item(headerId)
        checkData(header.uByte(0) == SIGNATURE) { "Expected a tree" }
        checkData(header.uByte(KEY_SIZE_OFFSET) == keySize) { "Unexpected size of a key" }
        valueSize = header.uByte(VALUE_SIZE_OFFSET)
        checkData(valueSize >= minValueSize) { "Unexpected size of a value" }
        level = header.uByte(LEVEL_OFFSET)
        checkData(level <= MAX_LEVEL) { "The tree has too many levels" }
        rootId = header.int(ROOT_OFFSET)
    }

    fun forEachRecord(action: (Bytes) -> Unit) {
        if (rootId != 0) forEachRecord(rootId, level, action)
    }

    private fun forEachRecord(itemId: Int, level: Int, action: (Bytes) -> Unit) {
        val item = heap.item(itemId)
        val recordSize = keySize + if (level == 0) valueSize else ID_SIZE
        checkData(item.size % recordSize == 0) { "Unexpected size of a list of records" }

        val count = item.size / recordSize
        // There can't be more records than fit into the heap, unless some of them are used multiple times.
        remainingRecords -= count.coerceAtLeast(1)
        checkData(remainingRecords >= 0) { "The tree has too many records" }

        repeat(count) { index ->
            val record = item.slice(index * recordSize, recordSize)
            if (level == 0) action(record) else forEachRecord(record.int(keySize), level - 1, action)
        }
    }
}
