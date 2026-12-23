package net.thunderbird.library.outlook.pst.internal

import net.thunderbird.library.outlook.pst.PstSource

private const val PAGE_SIZE = 512
private const val ENTRY_SIZE_OFFSET = 2
private const val LEVEL_OFFSET = 3
private const val MAX_DEPTH = 16
private const val PAGE_CACHE_SIZE = 256

/**
 * Finds entries in a B-tree made of pages. See [MS-PST] section 2.2.2.7.7.
 */
internal class BTree(
    private val source: PstSource,
    private val format: PstFormat,
    private val pageType: Int,
    private val rootPosition: Long,
) {
    private val pages = LruCache<Long, Page>(PAGE_CACHE_SIZE)

    fun find(key: Long): Bytes? {
        var page = readPage(rootPosition)
        var depth = 0
        while (page.level > 0) {
            // Files damaged in a way that makes a page refer to a wrong level exist. Usually, all entries can be found.
            checkData(depth++ < MAX_DEPTH) { "The tree has too many levels" }
            val entry = page.findLastEntry { it <= key } ?: return null
            page = readPage(getChildPosition(entry))
        }
        return page.findLastEntry { it <= key }?.takeIf { format.readId(it, 0) == key }
    }

    fun forEachEntry(action: (Bytes) -> Unit) {
        val visitedPositions = mutableSetOf(rootPosition)
        val remainingPositions = ArrayDeque(visitedPositions)
        while (remainingPositions.isNotEmpty()) {
            val page = readPage(remainingPositions.removeFirst())
            if (page.level == 0) {
                page.entries.forEach(action)
            } else {
                remainingPositions += page.entries.map(::getChildPosition).filter(visitedPositions::add)
            }
        }
    }

    /** An entry of a page that isn't a leaf contains the key, the ID and the position of another page. */
    private fun getChildPosition(entry: Bytes): Long = format.readId(entry, 2 * format.idSize)

    private fun readPage(position: Long): Page = pages.getOrPut(position) { loadPage(position) }

    private fun loadPage(position: Long): Page {
        checkData(position in 0..source.size - PAGE_SIZE) { "Page is outside of the file" }
        val buffer = ByteArray(PAGE_SIZE)
        checkData(source.read(position, buffer, PAGE_SIZE) == PAGE_SIZE) { "Page is incomplete" }

        val bytes = Bytes(buffer)
        checkData(bytes.uByte(PAGE_SIZE - format.trailerSize) == pageType) { "Unexpected type of a page" }
        val infoOffset = format.pageEntriesSize
        val entrySize = bytes.uByte(infoOffset + ENTRY_SIZE_OFFSET)
        checkData(entrySize >= 2 * format.idSize) { "Unexpected size of an entry" }
        val entries = bytes.slice(0, format.pageEntriesSize)
        return Page(
            level = bytes.uByte(infoOffset + LEVEL_OFFSET),
            entries = List(bytes.uByte(infoOffset)) { entries.slice(it * entrySize, entrySize) },
        )
    }

    private inner class Page(val level: Int, val entries: List<Bytes>) {
        inline fun findLastEntry(predicate: (Long) -> Boolean): Bytes? {
            return entries.lastOrNull { predicate(format.readId(it, 0)) }
        }
    }
}
