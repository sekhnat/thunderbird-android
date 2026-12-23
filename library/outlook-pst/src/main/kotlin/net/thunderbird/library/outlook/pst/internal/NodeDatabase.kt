package net.thunderbird.library.outlook.pst.internal

import net.thunderbird.library.outlook.pst.PstSource

private const val NODE_TREE_PAGE_TYPE = 0x81
private const val SUBNODE_BLOCK_TYPE = 2
private const val COUNT_OFFSET = 2

private const val DATA_FIELD = 1
private const val SUBNODES_FIELD = 2
private const val PARENT_FIELD = 3
private const val SUBNODE_FIELD_COUNT = 3

/**
 * @property dataId The ID of the block containing the data.
 * @property subnodesId The ID of the block containing the subnodes, or `0` if there are none.
 */
internal data class Node(val id: Int, val dataId: Long, val subnodesId: Long)

/**
 * Finds nodes. This is the lowest layer of the format. See [MS-PST] section 2.2.
 */
internal class NodeDatabase(source: PstSource) {
    private val header = PstHeader.read(source)
    private val blockReader = BlockReader(source, header)
    private val tree = BTree(source, header.format, NODE_TREE_PAGE_TYPE, header.nodeTreePosition)

    val format: PstFormat get() = header.format

    fun findNode(id: Int): Node? = tree.find(id.toLong())?.let(::readNode)

    fun getNode(id: Int): Node = findNode(id) ?: damaged("Node doesn't exist")

    /**
     * Calls [action] with the ID and the parent ID of each node.
     */
    fun forEachNode(action: (id: Int, parentId: Int) -> Unit) = tree.forEachEntry { entry ->
        action(entry.int(0), entry.int(PARENT_FIELD * format.idSize))
    }

    fun openData(node: Node): NodeData = NodeData.open(blockReader, format, node.dataId)

    fun readSubnodes(node: Node): Map<Int, Node> {
        if (node.subnodesId == 0L) return emptyMap()

        val block = readSubnodeBlock(node.subnodesId)
        return if (block.level == 0) {
            block.entries.map(::readNode)
        } else {
            block.entries.flatMap { entry ->
                val child = readSubnodeBlock(format.readId(entry, format.idSize))
                checkData(child.level == 0) { "Unexpected level of subnodes" }
                child.entries.map(::readNode)
            }
        }.associateBy { it.id }
    }

    private fun readSubnodeBlock(blockId: Long): SubnodeBlock {
        val block = blockReader.read(blockId)
        checkData(blockReader.isInternal(blockId) && block.uByte(0) == SUBNODE_BLOCK_TYPE) {
            "Expected a block containing subnodes"
        }
        val level = block.uByte(1)
        checkData(level <= 1) { "Unexpected level of subnodes" }

        val entrySize = format.idSize * if (level == 0) SUBNODE_FIELD_COUNT else 2
        return SubnodeBlock(
            level = level,
            entries = List(block.uShort(COUNT_OFFSET)) {
                block.slice(format.blockHeaderSize + it * entrySize, entrySize)
            },
        )
    }

    private fun readNode(entry: Bytes) = Node(
        id = entry.int(0),
        dataId = format.readId(entry, DATA_FIELD * format.idSize),
        subnodesId = format.readId(entry, SUBNODES_FIELD * format.idSize),
    )

    private class SubnodeBlock(val level: Int, val entries: List<Bytes>)
}
