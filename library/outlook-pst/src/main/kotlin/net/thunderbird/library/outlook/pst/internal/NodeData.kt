package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream

private const val DATA_TREE_TYPE = 1
private const val COUNT_OFFSET = 2
private const val SIZE_OFFSET = 4
private const val IDS_OFFSET = 8
private const val MAX_LEVEL = 2

/**
 * The data of a node, which can consist of multiple blocks. See [MS-PST] section 2.2.2.8.3.2.
 */
internal class NodeData private constructor(
    private val blockReader: BlockReader,
    private val blockIds: LongArray,
    val size: Long,
) {
    val blockCount: Int get() = blockIds.size

    fun block(index: Int): Bytes {
        checkData(index in blockIds.indices) { "Node has too few blocks" }
        return blockReader.read(blockIds[index])
    }

    fun readAll(maxSize: Int): Bytes {
        checkData(size <= maxSize) { "Value is too large" }
        if (blockCount == 1) return block(0)

        val result = openStream().use { it.readBytes() }
        checkData(result.size.toLong() == size) { "Node has an unexpected size" }
        return Bytes(result)
    }

    fun openStream(): InputStream = NodeInputStream(this)

    companion object {
        fun open(blockReader: BlockReader, format: PstFormat, blockId: Long): NodeData = when {
            blockId == 0L -> NodeData(blockReader, LongArray(0), size = 0)

            blockReader.isInternal(blockId) -> {
                val size = blockReader.read(blockId).uInt(SIZE_OFFSET)
                // Every block belongs to one position of the data. This prevents endless data made of a few blocks.
                checkData(size <= blockReader.fileSize) { "Node is larger than the file" }
                NodeData(blockReader, readBlockIds(blockReader, format, blockId, MAX_LEVEL), size)
            }

            else -> NodeData(blockReader, longArrayOf(blockId), blockReader.read(blockId).size.toLong())
        }

        private fun readBlockIds(reader: BlockReader, format: PstFormat, blockId: Long, maxLevel: Int): LongArray {
            checkData(reader.isInternal(blockId)) { "Expected a block containing references" }
            val block = reader.read(blockId)
            val level = block.uByte(1)
            checkData(block.uByte(0) == DATA_TREE_TYPE && level in 1..maxLevel) { "Unexpected type of a block" }

            val ids = LongArray(block.uShort(COUNT_OFFSET)) { format.readId(block, IDS_OFFSET + it * format.idSize) }
            return if (level == 1) {
                checkData(ids.none(reader::isInternal)) { "Expected a block containing data" }
                ids
            } else {
                ids.map { readBlockIds(reader, format, it, level - 1) }.concat()
            }
        }

        private fun List<LongArray>.concat(): LongArray {
            val result = LongArray(sumOf { it.size })
            var position = 0
            forEach { ids ->
                ids.copyInto(result, position)
                position += ids.size
            }
            return result
        }
    }
}

private class NodeInputStream(private val data: NodeData) : InputStream() {
    private var nextBlock = 0
    private var remaining = data.size
    private var buffer = ByteArray(0)
    private var position = 0

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) < 0) -1 else single[0].toUByte().toInt()
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length > 0 && !ensureBuffer()) return -1

        val count = minOf(length, buffer.size - position)
        buffer.copyInto(target, offset, position, position + count)
        position += count
        return count
    }

    override fun available(): Int = buffer.size - position

    private fun ensureBuffer(): Boolean {
        while (position == buffer.size && nextBlock < data.blockCount) {
            buffer = data.block(nextBlock++).toByteArray()
            position = 0
            remaining -= buffer.size
            checkData(remaining >= 0) { "Node contains more data than expected" }
        }
        val hasData = position < buffer.size
        checkData(hasData || remaining == 0L) { "Node contains less data than expected" }
        return hasData
    }
}
