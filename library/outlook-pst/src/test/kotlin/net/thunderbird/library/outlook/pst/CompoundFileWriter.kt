package net.thunderbird.library.outlook.pst

private const val HEADER_INDEX_COUNT = 109
private const val MINI_SECTOR_SIZE = 64
private const val MINI_CUTOFF = 4096
private const val FREE = -1
private const val END = -2
private const val TABLE_SECTOR = -3
private const val INDEX_SECTOR = -4

internal sealed interface TestEntry {
    class Storage(val children: Map<String, TestEntry>) : TestEntry
    class Stream(val data: ByteArray) : TestEntry
}

internal fun storage(vararg children: Pair<String, TestEntry>) = TestEntry.Storage(mapOf(*children))

/**
 * Creates files containing other files. See [MS-CFB].
 */
internal class CompoundFileWriter(private val sectorSize: Int = 512) {
    private val sectors = mutableListOf<ByteArray>()
    private val table = mutableListOf<Int>()
    private val miniStream = ByteWriter()
    private val miniTable = mutableListOf<Int>()
    private val entries = mutableListOf<Entry>()

    private class Entry(
        val name: String,
        val type: Int,
        var start: Int = 0,
        var size: Int = 0,
        var child: Int = FREE,
        var right: Int = FREE,
    )

    fun write(root: TestEntry.Storage): ByteArray {
        val rootEntry = Entry("Root Entry", type = 5).also { entries += it }
        addChildren(rootEntry, root)
        rootEntry.start = addSectors(miniStream.toByteArray())
        rootEntry.size = miniStream.size

        val miniTableStart = addSectors(bytes { miniTable.forEach { int(it) } }.padToSector(-1))
        val directoryStart = addSectors(bytes { entries.forEach { write(it) } })
        return createFile(directoryStart, miniTableStart)
    }

    private fun addChildren(parent: Entry, storage: TestEntry.Storage) {
        var previous: Entry? = null
        storage.children.forEach { (name, child) ->
            val entry = Entry(name, type = if (child is TestEntry.Storage) 1 else 2)
            val id = entries.size
            entries += entry
            if (previous == null) parent.child = id else previous.right = id
            previous = entry
            when (child) {
                is TestEntry.Storage -> addChildren(entry, child)

                is TestEntry.Stream -> {
                    entry.size = child.data.size
                    entry.start = if (child.data.size < MINI_CUTOFF) addMini(child.data) else addSectors(child.data)
                }
            }
        }
    }

    private fun addMini(data: ByteArray): Int {
        if (data.isEmpty()) return END
        val count = (data.size + MINI_SECTOR_SIZE - 1) / MINI_SECTOR_SIZE
        val start = miniTable.size
        repeat(count) { miniTable += if (it == count - 1) END else start + it + 1 }
        miniStream.bytes(data.copyOf(count * MINI_SECTOR_SIZE))
        return start
    }

    private fun addSectors(data: ByteArray): Int {
        if (data.isEmpty()) return END
        val count = (data.size + sectorSize - 1) / sectorSize
        val start = sectors.size
        repeat(count) { index ->
            sectors +=
                data.copyOfRange(index * sectorSize, minOf(data.size, (index + 1) * sectorSize)).copyOf(sectorSize)
            table += if (index == count - 1) END else start + index + 1
        }
        return start
    }

    private fun createFile(directoryStart: Int, miniTableStart: Int): ByteArray {
        val entriesPerSector = sectorSize / 4
        var tableCount = 0
        var indexCount = 0
        while (tableCount * entriesPerSector < table.size + tableCount + indexCount) {
            tableCount++
            indexCount =
                (tableCount - HEADER_INDEX_COUNT + entriesPerSector - 2).coerceAtLeast(0) / (entriesPerSector - 1)
        }
        val tableStart = sectors.size
        val indexStart = tableStart + tableCount
        repeat(tableCount) { table += TABLE_SECTOR }
        repeat(indexCount) { table += INDEX_SECTOR }
        while (table.size < tableCount * entriesPerSector) table += FREE

        val tableSectors = List(tableCount) { tableStart + it }
        val header = bytes {
            long(-0x1EE54E5E1FEE3030L)
            repeat(16) { byte(0) }
            short(0x3E)
            short(if (sectorSize == 512) 3 else 4)
            short(0xFFFE)
            short(if (sectorSize == 512) 9 else 12)
            short(6)
            repeat(6) { byte(0) }
            int(0)
            int(tableCount)
            int(directoryStart)
            int(0)
            int(MINI_CUTOFF)
            int(miniTableStart)
            int(0)
            int(if (indexCount == 0) END else indexStart)
            int(indexCount)
            repeat(HEADER_INDEX_COUNT) { int(tableSectors.getOrElse(it) { FREE }) }
        }
        return bytes {
            bytes(header.copyOf(sectorSize))
            sectors.forEach { bytes(it) }
            table.forEach { int(it) }
            repeat(indexCount) { index ->
                val first = HEADER_INDEX_COUNT + index * (entriesPerSector - 1)
                repeat(entriesPerSector - 1) { int(tableSectors.getOrElse(first + it) { FREE }) }
                int(if (index == indexCount - 1) END else indexStart + index + 1)
            }
        }
    }

    private fun ByteWriter.write(entry: Entry) {
        bytes("${entry.name}\u0000".toByteArray(Charsets.UTF_16LE).copyOf(64))
        short((entry.name.length + 1) * 2)
        byte(entry.type)
        byte(1)
        int(FREE)
        int(entry.right)
        int(entry.child)
        repeat(36) { byte(0) }
        int(entry.start)
        int(entry.size)
        // Old programs don't initialize the upper half.
        int(if (sectorSize == 512) 0x12345678 else 0)
    }

    private fun ByteArray.padToSector(value: Byte): ByteArray {
        val padding = ByteArray((sectorSize - size % sectorSize) % sectorSize) { value }
        return this + padding
    }
}
