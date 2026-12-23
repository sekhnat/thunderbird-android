package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream
import java.nio.charset.Charset

private const val CLIENT_SIGNATURE = 0xBC
private const val KEY_SIZE = 2
private const val VALUE_SIZE = 6
private const val TYPE_OFFSET = 2
private const val VALUE_OFFSET = 4

/**
 * The properties of an object. See [MS-PST] section 2.3.3.
 *
 * Properties that have an unexpected type are treated as if they didn't exist.
 */
internal class PropertyList(database: NodeDatabase, node: Node) {
    val subnodes: Map<Int, Node> = database.readSubnodes(node)
    private val heap = Heap(database.openData(node), CLIENT_SIGNATURE)
    private val values = PropertyValues(database, heap, subnodes)
    private val properties = buildMap {
        HeapTree(heap, heap.userRoot, KEY_SIZE, VALUE_SIZE).forEachRecord { record ->
            put(record.uShort(0), Property(record.uShort(TYPE_OFFSET), record.int(VALUE_OFFSET)))
        }
    }

    fun getType(id: Int): Int? = properties[id]?.type

    fun getInt(id: Int): Int? = properties[id]?.let { property ->
        when (property.type) {
            TYPE_INT32 -> property.value
            TYPE_INT16 -> property.value.toShort().toInt()
            else -> null
        }
    }

    fun getBoolean(id: Int): Boolean = getValue(id, TYPE_BOOLEAN)?.let { it and 1 != 0 } ?: false

    fun getTime(id: Int): Long? = getValue(id, TYPE_TIME)
        ?.let { values.read(it).long(0) }
        ?.takeIf { it > 0 }
        ?.toEpochMilliseconds()

    fun getBinary(id: Int): ByteArray? = getValue(id, TYPE_BINARY)?.let { values.read(it).toByteArray() }

    fun getBinaryList(id: Int): List<Bytes> {
        val list = getValue(id, TYPE_MULTIPLE_BINARY)?.let(values::read) ?: return emptyList()
        val count = list.int(0)
        checkData(count in 0..list.size / Int.SIZE_BYTES) { "List has too many items" }
        val offsets = List(count) { list.int((it + 1) * Int.SIZE_BYTES) } + list.size
        return offsets.zipWithNext { start, end -> list.slice(start, end - start) }
    }

    fun getString(id: Int, charset: Charset): String? = properties[id]?.let { property ->
        when (property.type) {
            TYPE_STRING, TYPE_STRING8 -> values.read(property.value).decodeString(property.type, charset)
            else -> null
        }
    }

    fun getSize(id: Int): Long = getValue(id, TYPE_BINARY)?.let(values::getSize) ?: 0

    fun openStream(id: Int): InputStream? = getValue(id, TYPE_BINARY)?.let(values::openStream)

    /**
     * Returns the subnode containing an object. See [MS-PST] section 2.3.3.5.
     */
    fun getObject(id: Int): Node? = getValue(id, TYPE_OBJECT)?.let { values.getSubnode(values.read(it).int(0)) }

    private fun getValue(id: Int, type: Int): Int? = properties[id]?.takeIf { it.type == type }?.value

    private class Property(val type: Int, val value: Int)
}
