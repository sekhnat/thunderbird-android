package net.thunderbird.library.outlook.pst

import net.thunderbird.library.outlook.pst.internal.BlockEncoding
import net.thunderbird.library.outlook.pst.internal.Bytes

private const val REGION_SIZE = 253_952
private const val FIRST_REGION = 0x4400
private const val PAGE_SIZE = 512
private const val MAX_BLOCK_DATA_SIZE = 8176

/** See [MS-PST] section 2.7.1. The last ones use the values chosen by the writer. */
private val MANDATORY_NODES = listOf(0x21, 0x61, 0x122, 0x12D, 0x12E, 0x12F, 0x1E1, 0x201, 0x60D, 0x60E, 0x60F, 0x610) +
    listOf(0x671, 0x692, 0x2223, 0x8022, 0x802D, 0x802E, 0x802F, 0x8042, 0x804D, 0x804E, 0x804F) +
    listOf(0x8062, 0x806D, 0x806E, 0x806F)

/**
 * Checks everything in a file that Outlook relies on, but the import ignores. It intentionally shares no code with the
 * writer, except for the encoding.
 */
internal class PstValidator(private val array: ByteArray) {
    private val file = Bytes(array)
    private val usedSlots = BooleanArray((array.size - FIRST_REGION) / 64)
    private val blocks = mutableMapOf<Long, Block>()
    private val references = mutableMapOf<Long, Int>()
    private val pageIds = mutableSetOf<Long>()
    private val nodes = mutableMapOf<Long, Node>()

    fun validate() {
        validateHeader()
        validateMaps()
        readTree(offset = 232, type = 0x80) { entry ->
            val block = Block(entry.long(8).toInt(), entry.uShort(16))
            check(entry.uShort(18) == 2) { "Unexpected reference count" }
            validateBlock(entry.long(0), block)
            blocks[entry.long(0)] = block
        }
        readTree(offset = 216, type = 0x81) { entry ->
            nodes[entry.long(0)] = Node(entry.long(8), entry.long(16), entry.int(24))
        }
        validateNodes()
        validateUsedSpace()
    }

    private fun validateHeader() {
        check(file.int(0) == 0x4E444221)
        check(file.int(4) == crc(8, 471)) { "Wrong partial checksum of the header" }
        check(file.int(524) == crc(8, 516)) { "Wrong checksum of the header" }
        check((array.size - FIRST_REGION) % REGION_SIZE == 0)
        check(file.long(184) == array.size.toLong()) { "Wrong file size" }
        check(file.long(192) == array.size.toLong() - REGION_SIZE) { "Wrong position of the last map" }
        check(file.int(248) == 2)
    }

    private fun validateMaps() {
        var freeSlots = 0L
        val densities = mutableMapOf<Int, Int>()
        repeat((array.size - FIRST_REGION) / REGION_SIZE) { region ->
            val position = FIRST_REGION + region * REGION_SIZE
            var pagePosition = position
            validateMapPage(pagePosition, type = 0x84)
            if (region % 8 ==
                0
            ) {
                validateMapPage(pagePosition + PAGE_SIZE, type = 0x83).also { pagePosition += PAGE_SIZE }
            }
            if (region == 128) validateMapPage(pagePosition + PAGE_SIZE, type = 0x82)

            val firstSlot = region * REGION_SIZE / 64
            repeat(3968) { slot ->
                val isUsed = array[position + slot / 8].toInt() and (0x80 shr (slot % 8)) != 0
                usedSlots[firstSlot + slot] = isUsed
                if (!isUsed) densities.merge(region, 1, Int::plus)
            }
            freeSlots += densities[region] ?: 0
        }
        check(file.long(200) == freeSlots * 64) { "Wrong size of the free space" }

        validatePage(0x4200, type = 0x86)
        val count = file.uByte(0x4201)
        val entries = List(count) { file.int(0x4208 + it * 4) }.map { (it and 0xFFFFF) to (it ushr 20) }
        entries.forEach { (region, free) -> check(free == (densities[region] ?: 0)) { "Wrong density" } }
        check(entries.map { it.second } == entries.map { it.second }.sortedDescending())
    }

    private fun validateMapPage(position: Int, type: Int) {
        val trailer = file.slice(position + 496, 16)
        check(trailer.uByte(0) == type && trailer.uByte(1) == type) { "Wrong type of a map" }
        check(trailer.uShort(2) == 0)
        check(trailer.int(4) == crc(position, 496)) { "Wrong checksum of a map" }
        check(trailer.long(8) == position.toLong())
        releaseSlots(position, PAGE_SIZE, isDeferred = true)
    }

    private fun validatePage(position: Int, type: Int) {
        val trailer = file.slice(position + 496, 16)
        val id = trailer.long(8)
        check(trailer.uByte(0) == type && trailer.uByte(1) == type) { "Wrong type of a page" }
        check(trailer.uShort(2) == signature(position, id)) { "Wrong signature of a page" }
        check(trailer.int(4) == crc(position, 496)) { "Wrong checksum of a page" }
        check(id in 1 until file.long(32) && pageIds.add(id)) { "Wrong ID of a page" }
    }

    private fun validateBlock(id: Long, block: Block) {
        val size = (block.size + 16 + 63) / 64 * 64
        val trailer = file.slice(block.position + size - 16, 16)
        check(block.position % 64 == 0)
        check(trailer.uShort(0) == block.size) { "Wrong size of a block" }
        check(trailer.uShort(2) == signature(block.position, id)) { "Wrong signature of a block" }
        check(trailer.int(4) == crc(block.position, block.size)) { "Wrong checksum of a block" }
        check(trailer.long(8) == id)
        check(id < file.long(516)) { "Wrong ID of a block" }
        releaseSlots(block.position, size)
    }

    private fun readTree(offset: Int, type: Int, onEntry: (Bytes) -> Unit) {
        var lastKey = 0L
        fun readPage(id: Long, position: Int, expectedLevel: Int?, minKey: Long) {
            validatePage(position, type)
            releaseSlots(position, PAGE_SIZE)
            check(file.long(position + 504) == id)
            val level = file.uByte(position + 491)
            check(expectedLevel == null || level == expectedLevel)
            val count = file.uByte(position + 488)
            val entrySize = file.uByte(position + 490)
            check(count in 1..file.uByte(position + 489) && file.uByte(position + 489) == 488 / entrySize)
            repeat(count) { index ->
                val entry = file.slice(position + index * entrySize, entrySize)
                val key = entry.long(0)
                if (index == 0) check(key == minKey || expectedLevel == null) { "Wrong key" }
                if (level == 0) {
                    check(key > lastKey) { "Entries are not sorted" }
                    lastKey = key
                    onEntry(entry)
                } else {
                    readPage(entry.long(8), entry.long(16).toInt(), level - 1, key)
                }
            }
        }
        readPage(file.long(offset), file.long(offset + 8).toInt(), expectedLevel = null, minKey = 0)
    }

    private fun validateNodes() {
        MANDATORY_NODES.forEach { check(it.toLong() in nodes) { "Node $it is missing" } }
        nodes.forEach { (id, node) ->
            val type = (id and 0x1F).toInt()
            when (type) {
                0x02, 0x03, 0x04 -> check(node.parentId.toLong() in nodes)
                else -> check(node.parentId == 0)
            }
            if (type in listOf(0x02, 0x04)) check(file.int(44 + type * 4) >= id shr 5) { "Wrong last index" }
            validateContent(type, node.dataId, node.subnodesId)
        }
        check(references.keys == blocks.keys && references.values.all { it == 1 }) { "Wrong references" }
    }

    private fun validateContent(type: Int, dataId: Long, subnodesId: Long) {
        val data = readData(dataId)
        val subnodes = readSubnodes(subnodesId)
        if (type in 0x0D..0x12) {
            check(data.first()[2] == 0xEC.toByte() && data.first()[3] == 0x7C.toByte())
        }
        if (type in 0x02..0x05) {
            check(data.first()[2] == 0xEC.toByte() && data.first()[3] == 0xBC.toByte())
        }
        if (type != 0x1F && data.isNotEmpty()) data.forEachIndexed(::validateHeapBlock)
        if (type == 0x04) check(0x692L in subnodes) { "Message without a table of recipients" }
        subnodes.forEach { (id, node) -> validateContent((id and 0x1F).toInt(), node.dataId, node.subnodesId) }
    }

    /** The offsets of the items must be sorted and within the block, and the information about free space correct. */
    private fun validateHeapBlock(index: Int, block: ByteArray) {
        val bytes = Bytes(block)
        val mapOffset = bytes.uShort(0)
        val count = bytes.uShort(mapOffset)
        val offsets = List(count + 1) { bytes.uShort(mapOffset + 4 + it * 2) }
        check(
            offsets.first() == if (index == 0) {
                12
            } else if (index % 128 == 8) {
                66
            } else {
                2
            },
        )
        check(offsets == offsets.sorted() && mapOffset - offsets.last() in 0..1)
        check(mapOffset % 2 == 0 && mapOffset + 4 + offsets.size * 2 == block.size)
    }

    private fun readData(id: Long): List<ByteArray> {
        if (id == 0L) return emptyList()
        val bytes = readBlock(id)
        return if (id and 2 == 0L) listOf(bytes) else readDataTree(Bytes(bytes))
    }

    private fun readDataTree(block: Bytes): List<ByteArray> {
        check(block.uByte(0) == 1 && block.uByte(1) in 1..2)
        val children = List(block.uShort(2)) { block.long(8 + it * 8) }
        check(children.all { (it and 2 == 0L) == (block.uByte(1) == 1) })
        val result = children.flatMap(::readData)
        check(block.uInt(4) == result.sumOf { it.size.toLong() }) { "Wrong size of a tree" }
        return result
    }

    private fun readSubnodes(id: Long): Map<Long, Node> {
        if (id == 0L) return emptyMap()
        val block = Bytes(readBlock(id))
        check(block.uByte(0) == 2 && id and 2 != 0L)
        val result = if (block.uByte(1) == 0) {
            List(block.uShort(2)) { index ->
                val entry = block.slice(8 + index * 24, 24)
                entry.long(0) to Node(entry.long(8), entry.long(16), parentId = 0)
            }
        } else {
            List(block.uShort(2)) { readSubnodes(block.long(16 + it * 16)).toList() }.flatten()
        }
        check(result.map { it.first } == result.map { it.first }.distinct().sorted())
        return result.toMap()
    }

    private fun readBlock(id: Long): ByteArray {
        references.merge(id, 1, Int::plus)
        val block = blocks.getValue(id)
        check(block.size in 1..MAX_BLOCK_DATA_SIZE)
        val bytes = array.copyOfRange(block.position, block.position + block.size)
        if (id and 2 == 0L) BlockEncoding.PERMUTE.decode(bytes, bytes.size, id)
        return bytes
    }

    private val deferredReleases = mutableListOf<Pair<Int, Int>>()

    private fun releaseSlots(position: Int, size: Int, isDeferred: Boolean = false) {
        if (isDeferred) {
            deferredReleases += position to size
            return
        }
        val firstSlot = (position - FIRST_REGION) / 64
        for (slot in firstSlot until firstSlot + size / 64) {
            check(usedSlots[slot]) { "Space is not marked as used, or used twice" }
            usedSlots[slot] = false
        }
    }

    private fun validateUsedSpace() {
        deferredReleases.forEach { (position, size) -> releaseSlots(position, size) }
        check(usedSlots.none { it }) { "Unused space is marked as used" }
    }

    /** The simplest way to calculate it, following [MS-PST] section 5.3. */
    private fun crc(offset: Int, length: Int): Int {
        var crc = 0
        for (index in offset until offset + length) {
            crc =
                CRC_TABLE[(crc xor array[index].toInt()) and 0xFF] xor (crc ushr 8)
        }
        return crc
    }

    private fun signature(position: Int, id: Long): Int {
        val value = position xor id.toInt()
        return ((value ushr 16) xor value) and 0xFFFF
    }

    private class Block(val position: Int, val size: Int)

    private class Node(val dataId: Long, val subnodesId: Long, val parentId: Int)

    private companion object {
        val CRC_TABLE = IntArray(256) { index ->
            var value = index
            repeat(8) { value = if (value and 1 != 0) (value ushr 1) xor 0xEDB88320.toInt() else value ushr 1 }
            value
        }
    }
}
