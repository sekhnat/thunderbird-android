package net.thunderbird.library.outlook.pst.internal.writer

internal const val PAGE_TYPE_BLOCKS = 0x80
internal const val PAGE_TYPE_NODES = 0x81

private const val ENTRIES_SIZE = 488
private const val INDEX_ENTRY_SIZE = 24

internal class PageReference(val id: Long, val position: Long)

/**
 * The first key and the location of pages.
 */
internal class PageReferences {
    private val keys = LongList()
    private val ids = LongList()
    private val positions = LongList()

    val size: Int get() = keys.size

    fun getKey(index: Int): Long = keys[index]

    operator fun get(index: Int) = PageReference(ids[index], positions[index])

    fun add(key: Long, page: PageReference) {
        keys.add(key)
        ids.add(page.id)
        positions.add(page.position)
    }

    fun addAll(other: PageReferences) {
        keys.addAll(other.keys)
        ids.addAll(other.ids)
        positions.addAll(other.positions)
    }
}

/**
 * Writes a list of sorted entries to the pages of a B-tree. See [MS-PST] section 2.2.2.7.7.
 */
internal class PageTreeWriter(
    private val type: Int,
    private val entrySize: Int,
    private val level: Int = 0,
    private val writePage: (type: Int, data: ByteArray) -> PageReference,
) {
    private val maxCount = ENTRIES_SIZE / entrySize
    private val entries = ByteBuilder(PAGE_SIZE)
    private var count = 0
    private var firstKey = 0L
    private val pages = PageReferences()

    fun add(key: Long, writeEntry: ByteBuilder.() -> Unit) {
        if (count == maxCount) flush()
        if (count == 0) firstKey = key
        entries.writeEntry()
        count++
        entries.padTo(count * entrySize)
    }

    /**
     * Returns the pages that were written.
     */
    fun finish(): PageReferences {
        if (count > 0) flush()
        return pages
    }

    private fun flush() {
        entries.padTo(ENTRIES_SIZE)
            .byte(count)
            .byte(maxCount)
            .byte(entrySize)
            .byte(level)
            .padTo(PAGE_DATA_SIZE)
        pages.add(firstKey, writePage(type, entries.toByteArray()))
        entries.clear()
        count = 0
    }

    companion object {
        /**
         * Writes the pages that are needed to find the [leaves], and returns the root of the tree.
         */
        fun writeIndex(
            type: Int,
            leaves: PageReferences,
            writePage: (type: Int, data: ByteArray) -> PageReference,
        ): PageReference {
            var pages = leaves
            var level = 0
            while (pages.size > 1) {
                level++
                val writer = PageTreeWriter(type, INDEX_ENTRY_SIZE, level, writePage)
                repeat(pages.size) { index ->
                    val key = pages.getKey(index)
                    val page = pages[index]
                    writer.add(key) { long(key).long(page.id).long(page.position) }
                }
                pages = writer.finish()
            }
            return pages[0]
        }
    }
}
