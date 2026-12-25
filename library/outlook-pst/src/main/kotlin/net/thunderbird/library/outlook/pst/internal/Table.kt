package net.thunderbird.library.outlook.pst.internal

import java.nio.charset.Charset

private const val CLIENT_SIGNATURE = 0x7C
private const val COLUMN_COUNT_OFFSET = 1
private const val BITMAP_START_OFFSET = 6
private const val ROW_SIZE_OFFSET = 8
private const val ROW_INDEX_OFFSET = 10
private const val ROWS_OFFSET = 14
private const val COLUMNS_OFFSET = 22

private const val COLUMN_SIZE = 8
private const val COLUMN_ID_OFFSET = 2
private const val COLUMN_DATA_OFFSET = 4
private const val COLUMN_BIT_OFFSET = 7

private const val ROW_ID_SIZE = 4

/**
 * A list of objects with some of their properties. See [MS-PST] section 2.3.4.
 */
internal class Table(private val database: NodeDatabase, node: Node) {
    private val heap = Heap(database.openData(node), CLIENT_SIGNATURE)
    private val values = PropertyValues(database, heap, database.readSubnodes(node))
    private val rowSize: Int
    private val bitmapStart: Int
    private val rowsId: Int
    private val columns: Map<Int, Column>

    /**
     * Maps the number of a row to its ID.
     */
    private val rowNumbers: Map<Int, Int>

    /**
     * The IDs of the objects.
     */
    val rowIds: Collection<Int> get() = rowNumbers.values

    init {
        val info = heap.item(heap.userRoot)
        checkData(info.uByte(0) == CLIENT_SIGNATURE) { "Expected a table" }
        bitmapStart = info.uShort(BITMAP_START_OFFSET)
        rowSize = info.uShort(ROW_SIZE_OFFSET)
        checkData(rowSize >= ROW_ID_SIZE) { "Unexpected size of a row" }
        rowsId = info.int(ROWS_OFFSET)
        columns = List(info.uByte(COLUMN_COUNT_OFFSET)) { index ->
            val column = info.slice(COLUMNS_OFFSET + index * COLUMN_SIZE, COLUMN_SIZE)
            column.uShort(COLUMN_ID_OFFSET) to Column(
                type = column.uShort(0),
                offset = column.uShort(COLUMN_DATA_OFFSET),
                bit = column.uByte(COLUMN_BIT_OFFSET),
            )
        }.toMap()
        rowNumbers = buildMap {
            HeapTree(heap, info.int(ROW_INDEX_OFFSET), ROW_ID_SIZE, minValueSize = Short.SIZE_BYTES)
                .forEachRecord { put(it.readRowNumber(), it.int(0)) }
        }
    }

    fun forEachRow(action: (Row) -> Unit) {
        var number = 0
        var remainingCount = rowNumbers.size
        forEachRowBlock { block ->
            repeat(block.size / rowSize) { index ->
                // Rows that were removed from the index can still be present.
                rowNumbers[number++]?.let { id ->
                    remainingCount--
                    action(Row(id, block.slice(index * rowSize, rowSize)))
                }
            }
        }
        checkData(remainingCount == 0) { "Table has too few rows" }
    }

    private fun forEachRowBlock(action: (Bytes) -> Unit) = when {
        rowsId == 0 -> Unit

        isHeapId(rowsId) -> action(heap.item(rowsId))

        else -> {
            val data = values.openData(rowsId)
            repeat(data.blockCount) { action(data.block(it)) }
        }
    }

    private fun Bytes.readRowNumber(): Int = if (size < 2 * ROW_ID_SIZE) uShort(ROW_ID_SIZE) else int(ROW_ID_SIZE)

    inner class Row(val id: Int, private val bytes: Bytes) : PropertyRow {
        override fun getInt(id: Int): Int? = getColumn(id, TYPE_INT32)?.let { bytes.int(it.offset) }

        override fun getString(id: Int, charset: Charset): String? {
            val column = getColumn(id, TYPE_STRING) ?: getColumn(id, TYPE_STRING8)
            return column?.let { values.read(bytes.int(it.offset)).decodeString(it.type, charset) }
        }

        private fun getColumn(id: Int, type: Int): Column? = columns[id]?.takeIf { it.type == type && it.isPresent() }

        private fun Column.isPresent(): Boolean {
            val flags = bytes.uByte(bitmapStart + bit / Byte.SIZE_BITS)
            return flags and (1 shl (Byte.SIZE_BITS - 1 - bit % Byte.SIZE_BITS)) != 0
        }
    }

    private class Column(val type: Int, val offset: Int, val bit: Int)
}
