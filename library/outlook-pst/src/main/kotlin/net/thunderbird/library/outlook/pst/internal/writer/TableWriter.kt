package net.thunderbird.library.outlook.pst.internal.writer

import net.thunderbird.library.outlook.pst.internal.TYPE_BOOLEAN
import net.thunderbird.library.outlook.pst.internal.TYPE_INT32
import net.thunderbird.library.outlook.pst.internal.TYPE_TIME

private const val CLIENT_SIGNATURE = 0x7C
private const val INFO_HEADER_SIZE = 22
private const val INFO_COLUMN_SIZE = 8

/** Both columns exist in every table, and must come first in a row. */
private const val COLUMN_ROW_ID = 0x67F2
private const val COLUMN_ROW_VERSION = 0x67F3

/**
 * @param columns The type of each column. The columns for the ID and the version of a row are added automatically.
 */
internal class TableLayout(columns: Map<Int, Int>) {
    private val columnsInRow: List<Column>
    private val bitmapStart: Int
    val rowSize: Int
    private val oneByteStart: Int

    /** The size of the description of the table. */
    val infoSize: Int get() = INFO_HEADER_SIZE + columnsInRow.size * INFO_COLUMN_SIZE

    init {
        val (small, large) = columns.toSortedMap().toList().partition { (_, type) -> type == TYPE_BOOLEAN }
        val rowColumns = listOf(COLUMN_ROW_ID to TYPE_INT32, COLUMN_ROW_VERSION to TYPE_INT32)
        var offset = 0
        columnsInRow = (rowColumns + large + small).mapIndexed { index, (id, type) ->
            Column(id, type, offset, index).also { offset += it.size }
        }
        oneByteStart = columnsInRow.filter { it.type != TYPE_BOOLEAN }.sumOf { it.size }
        bitmapStart = offset
        rowSize = bitmapStart + (columnsInRow.size + Byte.SIZE_BITS - 1) / Byte.SIZE_BITS
    }

    fun createInfo(rowIndexId: Int, rowsId: Int): ByteArray = buildBytes {
        byte(CLIENT_SIGNATURE)
        byte(columnsInRow.size)
        short(oneByteStart) // The end of columns with 4 or 8 bytes
        short(oneByteStart) // The end of columns with 2 bytes
        short(bitmapStart)
        short(rowSize)
        int(rowIndexId)
        int(rowsId)
        int(0)
        columnsInRow.sortedBy { it.id }.forEach { column ->
            short(column.type).short(column.id).short(column.offset).byte(column.size).byte(column.bit)
        }
    }

    fun createRow(id: Int, version: Int, values: Map<Int, PropertyValue>, writeValue: (ByteArray) -> Int): ByteArray {
        val row = ByteArray(rowSize)
        columnsInRow.forEach { column ->
            val value = when (column.id) {
                COLUMN_ROW_ID -> intValue(id)
                COLUMN_ROW_VERSION -> intValue(version)
                else -> values[column.id]
            } ?: return@forEach
            require(value.type == column.type)

            when (value) {
                is PropertyValue.Small if column.size == 1 -> row[column.offset] = value.value.toByte()
                is PropertyValue.Small -> row.setInt(column.offset, value.value)
                is PropertyValue.Large -> row.setLong(column.offset, value.value)
                is PropertyValue.Data -> row.setInt(column.offset, writeValue(value.value))
                is PropertyValue.Subnode -> error("Not supported")
            }
            val bitmapOffset = bitmapStart + column.bit / Byte.SIZE_BITS
            val mask = 1 shl (Byte.SIZE_BITS - 1 - column.bit % Byte.SIZE_BITS)
            row[bitmapOffset] = (row[bitmapOffset].toInt() or mask).toByte()
        }
        return row
    }

    private class Column(val id: Int, val type: Int, val offset: Int, val bit: Int) {
        val size: Int = when (type) {
            TYPE_BOOLEAN -> 1
            TYPE_TIME, TYPE_INT64 -> Long.SIZE_BYTES
            else -> Int.SIZE_BYTES
        }
    }
}

/**
 * Writes a list of objects with some of their properties. See [MS-PST] section 2.3.4.
 */
internal class TableWriter(private val database: NodeDatabaseWriter, private val layout: TableLayout) {
    private val heap = HeapWriter(database, CLIENT_SIGNATURE)
    private val subnodes = Subnodes(database)
    private val rowIndexId = heap.reserve(HEAP_TREE_HEADER_SIZE)
    private val infoId = heap.reserve(layout.infoSize)
    private val rowIndex = HeapTreeWriter(heap, keySize = Int.SIZE_BYTES, valueSize = Int.SIZE_BYTES)
    private val rowsPerBlock = MAX_BLOCK_DATA_SIZE / layout.rowSize
    private val rows = ByteBuilder()
    private val rowData = DataWriter(database)
    private var rowCount = 0

    /**
     * Adds a row. The IDs must be larger than the ones of all previous rows.
     *
     * @param values The values for the columns. Properties without a column are ignored.
     */
    fun addRow(id: Int, values: Map<Int, PropertyValue>) {
        if (rows.size == rowsPerBlock * layout.rowSize) {
            // Rows are never split. All blocks except for the last one must have the maximum size.
            rows.padTo(MAX_BLOCK_DATA_SIZE)
            rowData.addBlock(rows.array, rows.size)
            rows.clear()
        }
        rowIndex.add(buildBytes { int(id).int(rowCount) })
        rowCount++
        rows.bytes(layout.createRow(id, version = rowCount, values) { writeValue(heap, subnodes, it) })
    }

    fun finish(): NodeContent {
        val rowsId = when {
            rowCount == 0 -> 0

            rowData.size == 0L && rows.size <= MAX_HEAP_ITEM_SIZE -> heap.add(rows.toByteArray())

            else -> {
                rowData.addBlock(rows.array, rows.size)
                subnodes.addData(rowData.finish())
            }
        }
        heap.setReserved(rowIndexId, rowIndex.finish())
        heap.setReserved(infoId, layout.createInfo(rowIndexId, rowsId))
        return NodeContent(heap.finish(infoId), subnodes.finish())
    }
}
