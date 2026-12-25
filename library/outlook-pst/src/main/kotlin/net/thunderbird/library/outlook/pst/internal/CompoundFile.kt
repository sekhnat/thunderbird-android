package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream
import net.thunderbird.library.outlook.pst.PstException
import net.thunderbird.library.outlook.pst.PstSource

private const val SIGNATURE = -0x1EE54E5E1FEE3030L // D0 CF 11 E0 A1 B1 1A E1
private const val HEADER_SIZE = 512
private const val SECTOR_SHIFT_OFFSET = 30
private const val SMALL_SECTOR_SHIFT = 9
private const val LARGE_SECTOR_SHIFT = 12
private const val DIRECTORY_OFFSET = 48
private const val MINI_CUTOFF_OFFSET = 56
private const val MINI_TABLE_OFFSET = 60
private const val INDEX_OFFSET = 68
private const val HEADER_INDEX_OFFSET = 76
private const val HEADER_INDEX_COUNT = 109

private const val MINI_SECTOR_SIZE = 64

/** The numbers with a special meaning are negative when they are used as a signed int. */
private const val END_OF_CHAIN = -2

private const val ENTRY_SIZE = 128
private const val ENTRY_NAME_LENGTH_OFFSET = 64
private const val ENTRY_TYPE_OFFSET = 66
private const val ENTRY_LEFT_OFFSET = 68
private const val ENTRY_RIGHT_OFFSET = 72
private const val ENTRY_CHILD_OFFSET = 76
private const val ENTRY_START_OFFSET = 116
private const val ENTRY_SIZE_OFFSET = 120
private const val MAX_NAME_LENGTH = 64

private const val TYPE_STORAGE = 1
private const val TYPE_STREAM = 2
private const val TYPE_ROOT = 5

private const val INITIAL_CHAIN_SIZE = 16
private const val MINI_SECTOR_CACHE_SIZE = 16
private const val MAX_STREAM_SIZE = 64 * 1024 * 1024

/**
 * A file that contains other files and folders, which are called streams and storages. See [MS-CFB].
 *
 * Every list of sectors is limited by the size of the file, so that damaged files can't cause endless loops.
 */
internal class CompoundFile(private val source: PstSource) {
    private val header = readHeader()
    private val sectorShift = header.uShort(SECTOR_SHIFT_OFFSET)
    private val sectorSize = 1 shl sectorShift
    private val maxSectorCount = (source.size / sectorSize).toInt() + 1
    private val miniCutoff = header.uInt(MINI_CUTOFF_OFFSET)
    private val sectorTable = readSectorTable()
    private val miniSectorTable = readTable(getChain(sectorTable, header.int(MINI_TABLE_OFFSET), maxSectorCount))
    private val directory = getChain(sectorTable, header.int(DIRECTORY_OFFSET), maxSectorCount)
    private val visitedEntries = mutableSetOf<Int>()
    private val miniStreamSectors: IntArray
    private val miniStreamCache = LruCache<Int, Bytes>(MINI_SECTOR_CACHE_SIZE)

    val root: CompoundStorage

    init {
        val rootEntry = readEntry(0)
        checkData(rootEntry.type == TYPE_ROOT) { "Expected the root folder" }
        miniStreamSectors = getChain(sectorTable, rootEntry.start, maxSectorCount)
        root = CompoundStorage { readChildren(rootEntry) }
    }

    private fun readHeader(): Bytes {
        val buffer = ByteArray(HEADER_SIZE)
        val header = Bytes(buffer)
        val isComplete = source.read(position = 0, buffer, HEADER_SIZE) == HEADER_SIZE
        if (!isComplete || header.long(0) != SIGNATURE) throw PstException.NotPstFile("Unknown type of file")
        checkData(header.uShort(SECTOR_SHIFT_OFFSET).let { it == SMALL_SECTOR_SHIFT || it == LARGE_SECTOR_SHIFT }) {
            "Unexpected size of sectors"
        }
        return header
    }

    /**
     * The table contains the number of the sector following each sector.
     */
    private fun readSectorTable(): IntArray {
        val tableSectors = mutableListOf<Int>()
        repeat(HEADER_INDEX_COUNT) { tableSectors += header.int(HEADER_INDEX_OFFSET + it * Int.SIZE_BYTES) }

        var indexSector = header.int(INDEX_OFFSET)
        var remainingCount = maxSectorCount
        while (indexSector >= 0) {
            checkData(remainingCount-- > 0) { "Endless list of sectors" }
            val index = readSector(indexSector)
            val lastOffset = sectorSize - Int.SIZE_BYTES
            for (offset in 0 until lastOffset step Int.SIZE_BYTES) tableSectors += index.int(offset)
            indexSector = index.int(lastOffset)
        }
        val usedSectors = tableSectors.filter { it >= 0 }
        checkData(usedSectors.size <= maxSectorCount) { "The table is larger than the file" }
        return readTable(usedSectors.toIntArray())
    }

    private fun readTable(sectors: IntArray): IntArray {
        val count = sectorSize / Int.SIZE_BYTES
        val table = IntArray(sectors.size * count)
        sectors.forEachIndexed { index, number ->
            val sector = readSector(number)
            repeat(count) { table[index * count + it] = sector.int(it * Int.SIZE_BYTES) }
        }
        return table
    }

    private fun getChain(table: IntArray, start: Int, maxCount: Int): IntArray {
        var chain = IntArray(INITIAL_CHAIN_SIZE)
        var size = 0
        var sector = start
        while (sector >= 0) {
            checkData(size < maxCount) { "Endless list of sectors" }
            if (size == chain.size) chain = chain.copyOf(size * 2)
            chain[size++] = sector
            checkData(sector < table.size) { "Sector doesn't exist" }
            sector = table[sector]
        }
        checkData(size == 0 || sector == END_OF_CHAIN) { "List of sectors is incomplete" }
        return chain.copyOf(size)
    }

    private fun readSector(number: Int): Bytes = Bytes(ByteArray(sectorSize).also { readSector(number, it) })

    /** The last sector can be incomplete. */
    private fun readSector(number: Int, buffer: ByteArray) {
        val position = (number + 1L) shl sectorShift
        val count = source.read(position, buffer, sectorSize)
        checkData(count > 0) { "Sector is outside of the file" }
        buffer.fill(0, count, sectorSize)
    }

    private fun readEntry(id: Int): Entry {
        val entriesPerSector = sectorSize / ENTRY_SIZE
        checkData(id / entriesPerSector < directory.size) { "Entry doesn't exist" }
        val sector = readSector(directory[id / entriesPerSector])
        return Entry(sector.slice(id % entriesPerSector * ENTRY_SIZE, ENTRY_SIZE))
    }

    /**
     * The entries of a folder are the nodes of a binary tree.
     */
    private fun readChildren(parent: Entry): Map<String, CompoundEntry> = buildMap {
        val pendingIds = ArrayDeque(listOf(parent.child))
        while (pendingIds.isNotEmpty()) {
            val id = pendingIds.removeLast()
            if (id < 0) continue
            checkData(visitedEntries.add(id)) { "Entry is used multiple times" }

            val entry = readEntry(id)
            when (entry.type) {
                TYPE_STORAGE -> put(entry.name.uppercase(), CompoundStorage { readChildren(entry) })
                TYPE_STREAM -> put(entry.name.uppercase(), createStream(entry))
            }
            pendingIds += entry.left
            pendingIds += entry.right
        }
    }

    private fun createStream(entry: Entry): CompoundStream {
        checkData(entry.size in 0..source.size) { "Stream is larger than the file" }
        return CompoundStream(entry.size) {
            if (entry.size < miniCutoff) {
                val count = getSectorCount(entry.size, MINI_SECTOR_SIZE)
                val chain = getChain(miniSectorTable, entry.start, maxCount = miniSectorTable.size)
                checkData(chain.size >= count) { "Stream is incomplete" }
                SectorInputStream(entry.size, chain, MINI_SECTOR_SIZE, ::readMiniSector)
            } else {
                val chain = getChain(sectorTable, entry.start, maxSectorCount)
                checkData(chain.size >= getSectorCount(entry.size, sectorSize)) { "Stream is incomplete" }
                SectorInputStream(entry.size, chain, sectorSize, ::readSector)
            }
        }
    }

    private fun getSectorCount(size: Long, sectorSize: Int): Long = (size + sectorSize - 1) / sectorSize

    /** Small streams are stored together in another one. */
    private fun readMiniSector(number: Int, buffer: ByteArray) {
        val position = number.toLong() * MINI_SECTOR_SIZE
        val index = (position shr sectorShift).toInt()
        checkData(index < miniStreamSectors.size) { "Sector doesn't exist" }
        val sector = miniStreamCache.getOrPut(index) { readSector(miniStreamSectors[index]) }
        sector.slice((position and (sectorSize - 1L)).toInt(), MINI_SECTOR_SIZE).toByteArray().copyInto(buffer)
    }

    private inner class Entry(bytes: Bytes) {
        val type = bytes.uByte(ENTRY_TYPE_OFFSET)
        val left = bytes.int(ENTRY_LEFT_OFFSET)
        val right = bytes.int(ENTRY_RIGHT_OFFSET)
        val child = bytes.int(ENTRY_CHILD_OFFSET)
        val start = bytes.int(ENTRY_START_OFFSET)

        /** The upper half can contain anything if the sectors are small. */
        val size = if (sectorShift == SMALL_SECTOR_SHIFT) {
            bytes.uInt(ENTRY_SIZE_OFFSET)
        } else {
            bytes.long(ENTRY_SIZE_OFFSET)
        }
        val name: String = bytes.slice(0, bytes.uShort(ENTRY_NAME_LENGTH_OFFSET).coerceAtMost(MAX_NAME_LENGTH))
            .toByteArray().toString(Charsets.UTF_16LE).trimEnd('\u0000')
    }
}

internal sealed interface CompoundEntry

internal class CompoundStorage(readChildren: () -> Map<String, CompoundEntry>) : CompoundEntry {
    /** Maps the names in upper case to the contents. */
    val children: Map<String, CompoundEntry> by lazy(readChildren)

    fun getStorage(name: String): CompoundStorage? = children[name.uppercase()] as? CompoundStorage

    fun getStream(name: String): CompoundStream? = children[name.uppercase()] as? CompoundStream
}

internal class CompoundStream(val size: Long, private val open: () -> InputStream) : CompoundEntry {
    fun openStream(): InputStream = open()

    fun readAll(): Bytes {
        checkData(size <= MAX_STREAM_SIZE) { "Value is too large" }
        return Bytes(openStream().use { it.readBytes() })
    }
}

private class SectorInputStream(
    private var remaining: Long,
    private val sectors: IntArray,
    sectorSize: Int,
    private val readSector: (number: Int, buffer: ByteArray) -> Unit,
) : InputStream() {
    private val buffer = ByteArray(sectorSize)
    private var position = sectorSize
    private var nextSector = 0

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) < 0) -1 else single[0].toUByte().toInt()
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length > 0 && remaining == 0L) return -1
        if (length > 0 && position == buffer.size) {
            readSector(sectors[nextSector++], buffer)
            position = 0
        }

        val count = minOf(length.toLong(), remaining, (buffer.size - position).toLong()).toInt()
        buffer.copyInto(target, offset, position, position + count)
        position += count
        remaining -= count
        return count
    }

    override fun available(): Int = minOf(remaining, (buffer.size - position).toLong()).toInt()
}
