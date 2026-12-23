package net.thunderbird.library.outlook.pst.internal

private const val SIGNATURE = 0xEC
private const val SIGNATURE_OFFSET = 2
private const val CLIENT_SIGNATURE_OFFSET = 3
private const val USER_ROOT_OFFSET = 4

private const val TYPE_MASK = 0x1F
private const val INDEX_SHIFT = 5
private const val INDEX_MASK = 0x7FF
private const val BLOCK_INDEX_SHIFT = 16
private const val PAGE_MAP_HEADER_SIZE = 4

/**
 * Whether the ID refers to an item of a heap. Otherwise, it's the ID of a subnode.
 */
internal fun isHeapId(id: Int): Boolean = id and TYPE_MASK == 0

/**
 * A collection of small items. See [MS-PST] section 2.3.1.
 */
internal class Heap(private val data: NodeData, clientSignature: Int) {
    val size: Long get() = data.size
    val userRoot: Int

    init {
        val header = data.block(0)
        checkData(header.uByte(SIGNATURE_OFFSET) == SIGNATURE) { "Expected a heap" }
        checkData(header.uByte(CLIENT_SIGNATURE_OFFSET) == clientSignature) { "Heap has unexpected contents" }
        userRoot = header.int(USER_ROOT_OFFSET)
    }

    fun item(id: Int): Bytes {
        val index = (id ushr INDEX_SHIFT) and INDEX_MASK
        checkData(isHeapId(id) && index > 0) { "Invalid ID of a heap item" }

        val block = data.block(id ushr BLOCK_INDEX_SHIFT)
        val pageMapOffset = block.uShort(0)
        checkData(index <= block.uShort(pageMapOffset)) { "Heap item doesn't exist" }

        val entryOffset = pageMapOffset + PAGE_MAP_HEADER_SIZE + (index - 1) * Short.SIZE_BYTES
        val start = block.uShort(entryOffset)
        val end = block.uShort(entryOffset + Short.SIZE_BYTES)
        return block.slice(start, end - start)
    }
}
