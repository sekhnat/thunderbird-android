package net.thunderbird.library.outlook.pst.internal.writer

import net.thunderbird.library.outlook.pst.PstTarget

internal const val PAGE_SIZE = 512
internal const val PAGE_TRAILER_SIZE = 16
internal const val PAGE_DATA_SIZE = PAGE_SIZE - PAGE_TRAILER_SIZE

private const val FIRST_REGION_POSITION = 0x4400L
private const val SLOT_SIZE = 64
private const val SLOT_COUNT = PAGE_DATA_SIZE * Byte.SIZE_BITS
internal const val REGION_SIZE = SLOT_COUNT * SLOT_SIZE

private const val PAGE_MAP_INTERVAL = 8

/** The header contains the first part of these maps, which has 128 bytes. */
private const val HEADER_MAP_SIZE = 128
private const val FIRST_FREE_MAP = HEADER_MAP_SIZE
private const val FREE_MAP_INTERVAL = PAGE_DATA_SIZE
private const val FIRST_FREE_PAGE_MAP = HEADER_MAP_SIZE * Byte.SIZE_BITS * PAGE_MAP_INTERVAL
private const val FREE_PAGE_MAP_INTERVAL = PAGE_DATA_SIZE * Byte.SIZE_BITS * PAGE_MAP_INTERVAL

private const val PAGE_TYPE_FREE_MAP = 0x82
private const val PAGE_TYPE_PAGE_MAP = 0x83
private const val PAGE_TYPE_ALLOCATION_MAP = 0x84
private const val PAGE_TYPE_FREE_PAGE_MAP = 0x85
private const val PAGE_TYPE_DENSITY_LIST = 0x86

private const val DENSITY_LIST_BACKFILL_COMPLETE = 1
private const val DENSITY_LIST_MAX_COUNT = 119
private const val DENSITY_LIST_COUNT_BITS = 20

/**
 * Allocates space in the file. It consists of regions, each of them starting with a map of the space that is used. See
 * [MS-PST] section 2.2.2.7.2.
 *
 * Allocations never cross the end of a region, so the file is written one region at a time.
 */
internal class RegionWriter(private val target: PstTarget) {
    private val region = ByteArray(REGION_SIZE)
    private val usedSlots = ByteArray(PAGE_DATA_SIZE)
    private var usedSlotCount = 0
    private var offset = 0
    private var regionIndex = 0

    /** Contains the number of free slots in the upper bits, and the index of the region in the lower ones. */
    private val freeSlots = mutableListOf<Int>()

    private val regionPosition: Long get() = FIRST_REGION_POSITION + regionIndex.toLong() * REGION_SIZE

    /** The number of bytes that are used so far. */
    val position: Long get() = regionPosition + offset

    val lastMapPosition: Long get() = FIRST_REGION_POSITION + (freeSlots.size - 1L) * REGION_SIZE
    val endPosition: Long get() = lastMapPosition + REGION_SIZE
    val freeSpace: Long get() = freeSlots.sumOf { (it ushr DENSITY_LIST_COUNT_BITS).toLong() * SLOT_SIZE }

    init {
        startRegion()
    }

    /**
     * Allocates space for a block. The size must be a multiple of 64 bytes.
     *
     * @param write Writes the contents at the given offset of the array.
     */
    fun writeBlock(size: Int, write: (array: ByteArray, offset: Int, position: Long) -> Unit): Long {
        return write(size, alignment = SLOT_SIZE, write)
    }

    /**
     * Writes a page. Its trailer is added by this method.
     */
    fun writePage(type: Int, id: Long, data: ByteArray): Long {
        return write(PAGE_SIZE, alignment = PAGE_SIZE) { array, offset, position ->
            data.copyInto(array, offset)
            writePageTrailer(array, offset, type, id, calculateSignature(position, id))
        }
    }

    /**
     * Writes the remaining contents, except for the header.
     */
    fun finish() = finishRegion()

    /**
     * Creates the list of the regions with the most free space. See [MS-PST] section 2.2.2.7.4.
     */
    fun createDensityList(id: Long, position: Long): ByteArray {
        val entries = freeSlots.sortedByDescending { it ushr DENSITY_LIST_COUNT_BITS }.take(DENSITY_LIST_MAX_COUNT)
        val page = ByteBuilder(PAGE_SIZE)
            .byte(DENSITY_LIST_BACKFILL_COMPLETE)
            .byte(entries.size)
            .short(0)
            .int(0)
        entries.forEach(page::int)
        page.padTo(PAGE_SIZE)
        val signature = calculateSignature(position, id)
        return page.toByteArray().also { writePageTrailer(it, 0, PAGE_TYPE_DENSITY_LIST, id, signature) }
    }

    private fun write(size: Int, alignment: Int, write: (ByteArray, Int, Long) -> Unit): Long {
        offset = (offset + alignment - 1) / alignment * alignment
        if (offset + size > REGION_SIZE) {
            finishRegion()
            startRegion()
        }
        val position = position
        write(region, offset, position)
        markAsUsed(size)
        return position
    }

    private fun startRegion() {
        region.fill(0)
        usedSlots.fill(0)
        usedSlotCount = 0
        offset = 0
        markAsUsed(PAGE_SIZE)
        if (regionIndex % PAGE_MAP_INTERVAL == 0) writeUnusedMap(PAGE_TYPE_PAGE_MAP)
        if (isMapNeeded(FIRST_FREE_MAP, FREE_MAP_INTERVAL)) writeUnusedMap(PAGE_TYPE_FREE_MAP)
        if (isMapNeeded(FIRST_FREE_PAGE_MAP, FREE_PAGE_MAP_INTERVAL)) writeUnusedMap(PAGE_TYPE_FREE_PAGE_MAP)
    }

    private fun isMapNeeded(first: Int, interval: Int): Boolean {
        return regionIndex >= first && (regionIndex - first) % interval == 0
    }

    /** These maps are no longer used, but have to exist. */
    private fun writeUnusedMap(type: Int) {
        region.fill(-1, offset, offset + PAGE_DATA_SIZE)
        writePageTrailer(region, offset, type, id = position, signature = 0)
        markAsUsed(PAGE_SIZE)
    }

    private fun finishRegion() {
        usedSlots.copyInto(region)
        writePageTrailer(region, 0, PAGE_TYPE_ALLOCATION_MAP, id = regionPosition, signature = 0)
        target.write(regionPosition, region, REGION_SIZE)
        freeSlots += ((SLOT_COUNT - usedSlotCount) shl DENSITY_LIST_COUNT_BITS) or regionIndex
        regionIndex++
    }

    private fun markAsUsed(size: Int) {
        val firstSlot = offset / SLOT_SIZE
        val count = size / SLOT_SIZE
        for (slot in firstSlot until firstSlot + count) {
            val index = slot / Byte.SIZE_BITS
            val mask = 1 shl (Byte.SIZE_BITS - 1 - slot % Byte.SIZE_BITS)
            usedSlots[index] = (usedSlots[index].toInt() or mask).toByte()
        }
        usedSlotCount += count
        offset += size
    }
}

/**
 * See [MS-PST] section 2.2.2.7.1.
 */
private fun writePageTrailer(array: ByteArray, pageOffset: Int, type: Int, id: Long, signature: Int) {
    val trailer = ByteBuilder(PAGE_TRAILER_SIZE)
        .byte(type)
        .byte(type)
        .short(signature)
        .int(calculateChecksum(array, pageOffset, PAGE_DATA_SIZE))
        .long(id)
    trailer.array.copyInto(array, pageOffset + PAGE_DATA_SIZE)
}
