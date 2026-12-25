package net.thunderbird.library.outlook.pst.internal.writer

private const val CLIENT_SIGNATURE = 0xBC
private const val KEY_SIZE = 2
private const val VALUE_SIZE = 6

private const val FIRST_NODE_INDEX = 0x1000
internal const val NODE_TYPE_BITS = 5
private const val NODE_TYPE_DATA = 0x1F

/**
 * The nodes that belong to another node.
 */
internal class Subnodes(private val database: NodeDatabaseWriter) {
    private val nodes = mutableMapOf<Int, NodeContent>()
    private var nextIndex = FIRST_NODE_INDEX

    fun add(id: Int, content: NodeContent) {
        require(nodes.put(id, content) == null)
    }

    /** Adds a node for data that belongs to a property or table, and returns its ID. */
    fun addData(dataId: Long): Int {
        val id = (nextIndex++ shl NODE_TYPE_BITS) or NODE_TYPE_DATA
        add(id, NodeContent(dataId))
        return id
    }

    fun addData(data: ByteArray): Int = addData(database.writeData(data))

    /** Returns the ID of the block that contains the list, or `0` if there are no nodes. */
    fun finish(): Long = database.writeSubnodes(nodes)
}

internal fun NodeDatabaseWriter.writeData(data: ByteArray): Long {
    val writer = DataWriter(this)
    for (start in data.indices step MAX_BLOCK_DATA_SIZE) {
        writer.addBlock(data.copyOfRange(start, minOf(start + MAX_BLOCK_DATA_SIZE, data.size)))
    }
    return writer.finish()
}

/** Returns the ID of the item or subnode containing the value. */
internal fun writeValue(heap: HeapWriter, subnodes: Subnodes, value: ByteArray): Int = when {
    value.isEmpty() -> 0
    value.size <= MAX_HEAP_ITEM_SIZE -> heap.add(value)
    else -> subnodes.addData(value)
}

/**
 * Writes the properties of an object. See [MS-PST] section 2.3.3.
 *
 * @param subnodes Can already contain other parts of the object.
 */
internal fun NodeDatabaseWriter.writeProperties(
    properties: Map<Int, PropertyValue>,
    subnodes: Subnodes = Subnodes(this),
): NodeContent {
    val heap = HeapWriter(this, CLIENT_SIGNATURE)
    val rootId = heap.reserve(HEAP_TREE_HEADER_SIZE)
    val tree = HeapTreeWriter(heap, KEY_SIZE, VALUE_SIZE)
    properties.toSortedMap().forEach { (id, property) ->
        val value = when (property) {
            is PropertyValue.Small -> property.value
            is PropertyValue.Large -> heap.add(buildBytes { long(property.value) })
            is PropertyValue.Data -> writeValue(heap, subnodes, property.value)
            is PropertyValue.Subnode -> property.nodeId
        }
        tree.add(buildBytes { short(id).short(property.type).int(value) })
    }
    heap.setReserved(rootId, tree.finish())
    return NodeContent(heap.finish(rootId), subnodes.finish())
}
