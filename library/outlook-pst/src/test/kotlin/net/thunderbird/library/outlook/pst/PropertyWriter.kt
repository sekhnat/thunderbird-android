package net.thunderbird.library.outlook.pst

import net.thunderbird.library.outlook.pst.internal.PstFormat
import net.thunderbird.library.outlook.pst.internal.TYPE_BINARY
import net.thunderbird.library.outlook.pst.internal.TYPE_BOOLEAN
import net.thunderbird.library.outlook.pst.internal.TYPE_INT32
import net.thunderbird.library.outlook.pst.internal.TYPE_MULTIPLE_BINARY
import net.thunderbird.library.outlook.pst.internal.TYPE_OBJECT
import net.thunderbird.library.outlook.pst.internal.TYPE_STRING
import net.thunderbird.library.outlook.pst.internal.TYPE_STRING8
import net.thunderbird.library.outlook.pst.internal.TYPE_TIME

private const val MAX_HEAP_ITEM_SIZE = 3580

/** The value of a property as it is stored in the file. */
internal class TestValue(val type: Int, val data: ByteArray, val subnodesId: Long = 0) {
    val isInline: Boolean get() = type == TYPE_INT32 || type == TYPE_BOOLEAN
}

internal fun int(value: Int) = TestValue(TYPE_INT32, bytes { int(value) })
internal fun boolean(value: Boolean) = TestValue(TYPE_BOOLEAN, bytes { int(if (value) 1 else 0) })
internal fun string(value: String) = TestValue(TYPE_STRING, value.toByteArray(Charsets.UTF_16LE))
internal fun string8(value: String, charset: String) = TestValue(TYPE_STRING8, value.toByteArray(charset(charset)))
internal fun binary(value: ByteArray) = TestValue(TYPE_BINARY, value)
internal fun time(epochMilliseconds: Long) =
    TestValue(TYPE_TIME, bytes { long((epochMilliseconds + 11_644_473_600_000) * 10_000) })

internal fun binaryList(values: List<ByteArray>) = TestValue(
    TYPE_MULTIPLE_BINARY,
    bytes {
        int(values.size)
        values.runningFold(4 + values.size * 4) { offset, value -> offset + value.size }.dropLast(1).forEach { int(it) }
        values.forEach { bytes(it) }
    },
)

/** Refers to another node, like an attached message. */
internal class TestObject(val dataId: Long, val subnodesId: Long)

/**
 * Creates the structures stored in the data of a node. See [MS-PST] section 2.3.
 */
internal class PropertyWriter(private val writer: PstWriter) {
    /** Returns the IDs of the blocks containing the data and the subnodes. */
    fun addProperties(
        properties: Map<Int, TestValue>,
        subnodes: Map<Int, Pair<Long, Long>> = emptyMap(),
        objects: Map<Int, TestObject> = emptyMap(),
    ): Pair<Long, Long> {
        val heap = HeapWriter(clientSignature = 0xBC)
        val allSubnodes = subnodes.toMutableMap()
        val values = ValueWriter(heap, allSubnodes)
        val objectValues = objects.mapValues { (_, value) ->
            val nodeId = values.nextNodeId()
            allSubnodes[nodeId] = value.dataId to value.subnodesId
            TestValue(
                TYPE_OBJECT,
                bytes {
                    int(nodeId)
                    int(0)
                },
            )
        }
        val records = (properties + objectValues).toSortedMap().map { (id, value) ->
            bytes {
                short(id)
                short(value.type)
                if (value.isInline) bytes(value.data) else int(values.write(value))
            }
        }
        heap.userRoot = heap.addTree(keySize = 2, valueSize = 6, records)
        return writer.addDataBlocks(heap.build()) to writer.addSubnodes(allSubnodes)
    }

    /**
     * @param rows Maps the ID of each row to its values. All types of columns are 4 bytes long.
     */
    @Suppress("LongMethod")
    fun addTable(rows: Map<Int, Map<Int, TestValue>>, staleRows: Int = 0): Pair<Long, Long> {
        val heap = HeapWriter(clientSignature = 0x7C)
        val subnodes = mutableMapOf<Int, Pair<Long, Long>>()
        val values = ValueWriter(heap, subnodes)
        val columns = rows.values.flatMap { row ->
            row.map { it.key to it.value.type }
        }.distinct().sortedBy { it.first }
        val bitmapStart = 4 + columns.size * 4
        val rowSize = bitmapStart + columns.size / 8 + 1

        val rowData = List(staleRows) { ByteArray(rowSize) { 0x11 } } + rows.map { (id, row) ->
            val bitmap = ByteArray(rowSize - bitmapStart)
            bytes {
                int(id)
                columns.forEachIndexed { index, (columnId, type) ->
                    val value = row[columnId]?.takeIf { it.type == type }
                    when {
                        value == null -> int(0x7F7F7F7F)
                        value.isInline -> bytes(value.data)
                        else -> int(values.write(value))
                    }
                    if (value != null) {
                        bitmap[index / 8] = (bitmap[index / 8].toInt() or (0x80 shr (index % 8))).toByte()
                    }
                }
                bytes(bitmap)
            }
        }
        val rowIndex = heap.addTree(
            keySize = 4,
            valueSize = if (writer.format == PstFormat.UNICODE) 4 else 2,
            records = rows.keys.withIndex().sortedBy { it.value.toUInt() }.map { (index, id) ->
                bytes {
                    int(id)
                    if (writer.format == PstFormat.UNICODE) int(staleRows + index) else short(staleRows + index)
                }
            },
        )
        val rowsId = if (rowData.isEmpty()) 0 else values.nextNodeId()
        if (rowsId != 0) {
            // Rows are never split. The unused space at the end of a block doesn't contain anything meaningful.
            val rowBlocks = rowData.chunked(writer.maxDataSize / rowSize) { it.reduce(ByteArray::plus) }
            subnodes[rowsId] = writer.addDataBlocks(
                rowBlocks.mapIndexed { index, block ->
                    if (index ==
                        rowBlocks.lastIndex
                    ) {
                        block
                    } else {
                        block + ByteArray(writer.maxDataSize - block.size) { 0x22 }
                    }
                },
            ) to 0L
        }
        heap.userRoot = heap.add(
            bytes {
                byte(0x7C)
                byte(columns.size)
                repeat(3) { short(bitmapStart) }
                short(rowSize)
                int(rowIndex)
                int(rowsId)
                int(0)
                columns.forEachIndexed { index, (columnId, type) ->
                    short(type)
                    short(columnId)
                    short(4 + index * 4)
                    byte(4)
                    byte(index)
                }
            },
        )
        return writer.addDataBlocks(heap.build()) to writer.addSubnodes(subnodes)
    }

    private inner class ValueWriter(
        private val heap: HeapWriter,
        private val subnodes: MutableMap<Int, Pair<Long, Long>>,
    ) {
        private var nextNodeIndex = 0x1000

        fun nextNodeId(): Int = (nextNodeIndex++ shl 5) or 0x1F

        fun write(value: TestValue): Int = when {
            value.data.isEmpty() -> 0
            value.data.size <= MAX_HEAP_ITEM_SIZE -> heap.add(value.data)
            else -> nextNodeId().also { subnodes[it] = writer.addData(value.data) to 0L }
        }
    }

    private inner class HeapWriter(private val clientSignature: Int) {
        private val blocks = mutableListOf(mutableListOf<ByteArray>())
        var userRoot = 0

        fun add(item: ByteArray): Int {
            require(item.size <= MAX_HEAP_ITEM_SIZE)
            val size = 80 + blocks.last().sumOf { it.size + 2 }
            if (size + item.size + 2 > writer.maxDataSize) blocks += mutableListOf<ByteArray>()
            blocks.last() += item
            return ((blocks.size - 1) shl 16) or (blocks.last().size shl 5)
        }

        fun addTree(keySize: Int, valueSize: Int, records: List<ByteArray>): Int {
            var level = 0
            var items = records.toItems()
            while (items.size > 1) {
                level++
                items = items.map { (key, id) ->
                    bytes {
                        bytes(key.copyOf(keySize))
                        int(id)
                    }
                }.toItems()
            }
            return add(
                bytes {
                    byte(0xB5)
                    byte(keySize)
                    byte(valueSize)
                    byte(level)
                    int(items.firstOrNull()?.second ?: 0)
                },
            )
        }

        private fun List<ByteArray>.toItems(): List<Pair<ByteArray, Int>> {
            if (isEmpty()) return emptyList()
            return chunked(MAX_HEAP_ITEM_SIZE / first().size) { it.first() to add(it.reduce(ByteArray::plus)) }
        }

        fun build(): List<ByteArray> = blocks.mapIndexed { blockIndex, items ->
            val headerSize = when {
                blockIndex == 0 -> 12
                blockIndex % 128 == 8 -> 66
                else -> 2
            }
            val offsets = items.runningFold(headerSize) { offset, item -> offset + item.size }
            val mapOffset = (offsets.last() + 1) / 2 * 2
            bytes {
                short(mapOffset)
                if (blockIndex == 0) {
                    byte(0xEC)
                    byte(clientSignature)
                    int(userRoot)
                }
                repeat(headerSize - size) { byte(0) }
                items.forEach { bytes(it) }
                repeat(mapOffset - size) { byte(0) }
                short(items.size)
                short(0)
                offsets.forEach { short(it) }
            }
        }
    }
}
