package net.thunderbird.library.outlook.pst

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.TreeMap
import net.thunderbird.library.outlook.pst.internal.BlockEncoding
import net.thunderbird.library.outlook.pst.internal.Bytes
import net.thunderbird.library.outlook.pst.internal.PstFormat

private const val PAGE_SIZE = 512
private const val PAGE_TYPE_BLOCKS = 0x80
private const val PAGE_TYPE_NODES = 0x81
private const val MAX_BLOCK_SIZE = 8192

/**
 * Creates files containing the structures of the node database layer. See [MS-PST] section 2.2.
 */
internal class PstWriter(
    val format: PstFormat = PstFormat.UNICODE,
    private val encoding: BlockEncoding = BlockEncoding.PERMUTE,
    firstPosition: Long = 0x4400,
) {
    private val chunks = TreeMap<Long, ByteArray>()
    private val blocks = TreeMap<Long, ByteArray>()
    private val nodes = TreeMap<Long, ByteArray>()
    private var position = firstPosition
    private var nextBlockId = 4L
    private var nextPageId = 1L

    val maxDataSize: Int = MAX_BLOCK_SIZE - format.trailerSize

    fun addNode(id: Int, dataId: Long, subnodesId: Long = 0, parentId: Int = 0) {
        nodes[id.toLong()] = bytes {
            id(id.toLong())
            id(dataId)
            id(subnodesId)
            int(parentId)
            if (format == PstFormat.UNICODE) int(0)
        }
    }

    fun addData(data: ByteArray): Long = addDataBlocks(data.toList().chunked(maxDataSize) { it.toByteArray() })

    fun addDataBlocks(dataBlocks: List<ByteArray>): Long {
        val ids = dataBlocks.map { addBlock(it) }
        if (ids.size <= 1) return ids.firstOrNull() ?: 0

        val maxCount = (maxDataSize - 8) / format.idSize
        val levelOne = ids.zip(dataBlocks).chunked(maxCount) { children ->
            val size = children.sumOf { it.second.size }
            addDataTreeBlock(level = 1, size, children.map { it.first }) to size
        }
        return levelOne.singleOrNull()?.first
            ?: addDataTreeBlock(level = 2, levelOne.sumOf { it.second }, levelOne.map { it.first })
    }

    fun addDataTreeBlock(level: Int, size: Int, ids: List<Long>): Long = addBlock(
        bytes {
            byte(1)
            byte(level)
            short(ids.size)
            int(size)
            ids.forEach { id(it) }
        },
        isInternal = true,
    )

    /**
     * @param subnodes Maps node IDs to the IDs of the blocks containing the data and the subnodes.
     */
    fun addSubnodes(subnodes: Map<Int, Pair<Long, Long>>, maxCount: Int = 300): Long {
        if (subnodes.isEmpty()) return 0
        val leaves = subnodes.toSortedMap().toList().chunked(maxCount).map { entries ->
            entries.first().first to addSubnodeBlock(level = 0, entries.size) {
                entries.forEach { (nodeId, blockIds) ->
                    id(nodeId.toLong())
                    id(blockIds.first)
                    id(blockIds.second)
                }
            }
        }
        return leaves.singleOrNull()?.second ?: addSubnodeBlock(level = 1, leaves.size) {
            leaves.forEach { (nodeId, blockId) ->
                id(nodeId.toLong())
                id(blockId)
            }
        }
    }

    private fun addSubnodeBlock(level: Int, count: Int, writeEntries: ByteWriter.() -> Unit): Long = addBlock(
        bytes {
            byte(2)
            byte(level)
            short(count)
            if (format == PstFormat.UNICODE) int(0)
            writeEntries()
        },
        isInternal = true,
    )

    fun addBlock(data: ByteArray, isInternal: Boolean = false): Long {
        require(data.size <= maxDataSize)
        val id = nextBlockId or if (isInternal) 2 else 0
        nextBlockId += 4

        val size = (data.size + format.trailerSize + 63) / 64 * 64
        val content = if (isInternal) data else encode(data, id)
        chunks[position] = bytes {
            bytes(content)
            repeat(size - format.trailerSize - data.size) { byte(0) }
            short(data.size)
            short(0)
            trailerIds(id)
        }
        blocks[id] = bytes {
            id(id)
            id(position)
            short(data.size)
            short(2)
            if (format == PstFormat.UNICODE) int(0)
        }
        position += size
        return id
    }

    /** The methods for decoding are the only ones that exist, so this searches the value producing the right result. */
    private fun encode(data: ByteArray, id: Long): ByteArray {
        if (encoding == BlockEncoding.CYCLIC) return data.copyOf().also { encoding.decode(it, it.size, id) }

        val table = ByteArray(256) { it.toByte() }.also { encoding.decode(it, it.size, id) }
        val inverse = ByteArray(256)
        table.forEachIndexed { index, value -> inverse[value.toInt() and 0xFF] = index.toByte() }
        return ByteArray(data.size) { inverse[data[it].toInt() and 0xFF] }
    }

    fun build(): TestSource {
        position = (position + PAGE_SIZE - 1) / PAGE_SIZE * PAGE_SIZE
        val nodeTree = addTree(PAGE_TYPE_NODES, nodes)
        val blockTree = addTree(PAGE_TYPE_BLOCKS, blocks)
        chunks[0] = if (format == PstFormat.UNICODE) {
            createHeader(
                version = 23,
                nodeTreeOffset = 224,
                blockTreeOffset = 240,
                encodingOffset = 513,
                nodeTree,
                blockTree,
            )
        } else {
            createHeader(
                version = 14,
                nodeTreeOffset = 188,
                blockTreeOffset = 196,
                encodingOffset = 461,
                nodeTree,
                blockTree,
            )
        }
        return TestSource(chunks, position)
    }

    @Suppress("LongParameterList")
    private fun createHeader(
        version: Int,
        nodeTreeOffset: Int,
        blockTreeOffset: Int,
        encodingOffset: Int,
        nodeTree: Long,
        blockTree: Long,
    ): ByteArray {
        val header = ByteArray(564)
        "!BDN".toByteArray().copyInto(header)
        "SM".toByteArray().copyInto(header, 8)
        header[10] = version.toByte()
        bytes { id(nodeTree) }.copyInto(header, nodeTreeOffset)
        bytes { id(blockTree) }.copyInto(header, blockTreeOffset)
        header[encodingOffset] = encoding.id.toByte()
        return header
    }

    private fun addTree(type: Int, entries: Map<Long, ByteArray>): Long {
        var level = 0
        var pages = addPages(type, level, entries.toList())
        while (pages.size > 1) {
            level++
            pages = addPages(type, level, pages)
        }
        return format.readId(Bytes(pages.single().second), 2 * format.idSize)
    }

    /** Returns the entries for the next level. */
    private fun addPages(type: Int, level: Int, entries: List<Pair<Long, ByteArray>>): List<Pair<Long, ByteArray>> {
        val entrySize = entries.first().second.size
        val maxCount = format.pageEntriesSize / entrySize
        return entries.chunked(maxCount).map { pageEntries ->
            val id = nextPageId++
            val pagePosition = position
            chunks[pagePosition] = bytes {
                pageEntries.forEach { bytes(it.second) }
                repeat(format.pageEntriesSize - pageEntries.size * entrySize) { byte(0) }
                byte(pageEntries.size)
                byte(maxCount)
                byte(entrySize)
                byte(level)
                if (format == PstFormat.UNICODE) int(0)
                byte(type)
                byte(type)
                short(0)
                trailerIds(id)
            }
            position += PAGE_SIZE
            val key = pageEntries.first().first
            key to bytes {
                id(key)
                id(id)
                id(pagePosition)
            }
        }
    }

    private fun ByteWriter.trailerIds(id: Long) {
        if (format == PstFormat.UNICODE) int(0)
        id(id)
        if (format == PstFormat.ANSI) int(0)
    }

    private fun ByteWriter.id(value: Long) = if (format == PstFormat.UNICODE) long(value) else int(value.toInt())
}

internal class ByteWriter {
    private val output = ByteArrayOutputStream()

    val size: Int get() = output.size()

    fun byte(value: Int) = output.write(value)

    fun short(value: Int) {
        byte(value)
        byte(value shr 8)
    }

    fun int(value: Int) {
        short(value)
        short(value shr 16)
    }

    fun long(value: Long) {
        int(value.toInt())
        int((value shr 32).toInt())
    }

    fun bytes(value: ByteArray) = output.write(value)

    fun toByteArray(): ByteArray = output.toByteArray()
}

internal fun bytes(write: ByteWriter.() -> Unit): ByteArray = ByteWriter().apply(write).toByteArray()

/**
 * A file in memory. Parts without content don't need any space, so the file can be large.
 */
internal class TestSource(private val chunks: TreeMap<Long, ByteArray>, override val size: Long) : PstSource {
    var isClosed = false
        private set

    override fun read(position: Long, buffer: ByteArray, length: Int): Int {
        val end = minOf(position + length, size)
        if (end <= position) return 0
        buffer.fill(0, 0, length)
        val firstPosition = chunks.floorKey(position) ?: position
        chunks.subMap(firstPosition, end).forEach { (chunkPosition, chunk) ->
            val start = maxOf(position, chunkPosition)
            val chunkEnd = minOf(end, chunkPosition + chunk.size)
            if (start < chunkEnd) {
                chunk.copyInto(
                    buffer,
                    destinationOffset = (start - position).toInt(),
                    startIndex = (start - chunkPosition).toInt(),
                    endIndex = (chunkEnd - chunkPosition).toInt(),
                )
            }
        }
        return (end - position).toInt()
    }

    override fun close() {
        isClosed = true
    }

    fun toByteArray(): ByteArray = ByteArray(size.toInt()).also { read(0, it, it.size) }

    fun writeTo(channel: FileChannel) {
        chunks.forEach { (position, chunk) -> channel.write(ByteBuffer.wrap(chunk), position) }
    }
}
