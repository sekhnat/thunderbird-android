package net.thunderbird.library.outlook.pst.internal.writer

import java.util.TreeMap
import net.thunderbird.library.outlook.pst.PstTarget
import net.thunderbird.library.outlook.pst.internal.BlockEncoding

private const val MAX_BLOCK_SIZE = 8192
private const val BLOCK_ALIGNMENT = 64
private const val BLOCK_TRAILER_SIZE = 16

/** The number of bytes that fit into one block. */
internal const val MAX_BLOCK_DATA_SIZE = MAX_BLOCK_SIZE - BLOCK_TRAILER_SIZE

private const val BLOCK_ENTRY_SIZE = 24
private const val NODE_ENTRY_SIZE = 32

private const val FIRST_BLOCK_ID = 4L
private const val BLOCK_ID_STEP = 4L
private const val INTERNAL_BLOCK_FLAG = 2L

/** One reference by the list of blocks, and one by the object the block belongs to. */
private const val REFERENCE_COUNT = 2

private const val DENSITY_LIST_POSITION = 0x4200

/**
 * The location of the data of a node, and of its subnodes.
 */
internal class NodeContent(val dataId: Long, val subnodesId: Long = 0)

/**
 * Writes the nodes and blocks of a file. See [MS-PST] section 2.2.
 */
internal class NodeDatabaseWriter(private val target: PstTarget) {
    private val regionWriter = RegionWriter(target)
    private val writePage = { type: Int, data: ByteArray ->
        val id = nextPageId++
        PageReference(id, regionWriter.writePage(type, id, data))
    }
    private val blocks = PageTreeWriter(PAGE_TYPE_BLOCKS, BLOCK_ENTRY_SIZE, writePage = writePage)
    private val messageNodes = PageTreeWriter(PAGE_TYPE_NODES, NODE_ENTRY_SIZE, writePage = writePage)
    private val otherNodes = TreeMap<Int, Node>()
    private var lastMessageNodeId = 0
    private var nextBlockId = FIRST_BLOCK_ID
    private var nextPageId = 1L

    /** The number of bytes that were written so far. */
    val size: Long get() = regionWriter.position

    /**
     * Writes a block, and returns its ID.
     */
    fun writeBlock(data: ByteArray, length: Int = data.size, isInternal: Boolean = false): Long {
        require(length in 1..MAX_BLOCK_DATA_SIZE)
        val id = nextBlockId or if (isInternal) INTERNAL_BLOCK_FLAG else 0
        nextBlockId += BLOCK_ID_STEP

        val size = (length + BLOCK_TRAILER_SIZE + BLOCK_ALIGNMENT - 1) / BLOCK_ALIGNMENT * BLOCK_ALIGNMENT
        val blockPosition = regionWriter.writeBlock(size) { array, offset, position ->
            data.copyInto(array, offset, 0, length)
            if (!isInternal) BlockEncoding.encodePermute(array, offset, length)
            val trailer = ByteBuilder(BLOCK_TRAILER_SIZE)
                .short(length)
                .short(calculateSignature(position, id))
                .int(calculateChecksum(array, offset, length))
                .long(id)
            trailer.array.copyInto(array, offset + size - BLOCK_TRAILER_SIZE)
        }
        blocks.add(id) { long(id).long(blockPosition).short(length).short(REFERENCE_COUNT) }
        return id
    }

    /**
     * Adds a node for a message. The IDs must be larger than the ones of all previous nodes.
     */
    fun addMessageNode(id: Int, content: NodeContent, parentId: Int) {
        require(id > lastMessageNodeId)
        lastMessageNodeId = id
        messageNodes.add(id, content, parentId)
    }

    /**
     * Adds another node. Their IDs must be smaller than the ones of messages.
     */
    fun addNode(id: Int, content: NodeContent, parentId: Int = 0) {
        require(otherNodes.put(id, Node(content, parentId)) == null)
    }

    /**
     * Completes the file.
     *
     * @param lastIndexes The last index that was used for each type of nodes.
     */
    fun finish(lastIndexes: IntArray) {
        val nodes = PageTreeWriter(PAGE_TYPE_NODES, NODE_ENTRY_SIZE, writePage = writePage)
        otherNodes.forEach { (id, node) -> nodes.add(id, node.content, node.parentId) }
        val nodePages = nodes.finish().apply { addAll(messageNodes.finish()) }
        val nodeTree = PageTreeWriter.writeIndex(PAGE_TYPE_NODES, nodePages, writePage)
        val blockTree = PageTreeWriter.writeIndex(PAGE_TYPE_BLOCKS, blocks.finish(), writePage)
        val densityListId = nextPageId++
        regionWriter.finish()

        val header = createHeader(
            HeaderContent(
                nextBlockId = nextBlockId,
                nextPageId = nextPageId,
                lastIndexes = lastIndexes,
                fileSize = regionWriter.endPosition,
                lastMapPosition = regionWriter.lastMapPosition,
                freeSpace = regionWriter.freeSpace,
                nodeTree = nodeTree,
                blockTree = blockTree,
            ),
        )
        val beginning = ByteBuilder(DENSITY_LIST_POSITION + PAGE_SIZE)
            .bytes(header)
            .padTo(DENSITY_LIST_POSITION)
            .bytes(regionWriter.createDensityList(densityListId, DENSITY_LIST_POSITION.toLong()))
        target.write(0, beginning.array, beginning.size)
    }

    private fun PageTreeWriter.add(id: Int, content: NodeContent, parentId: Int) {
        add(id.toLong()) { long(id.toLong()).long(content.dataId).long(content.subnodesId).int(parentId) }
    }

    private class Node(val content: NodeContent, val parentId: Int)
}
