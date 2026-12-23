package net.thunderbird.library.outlook.pst.internal

/**
 * The two variants of the format. They contain the same structures, but use a different size for block IDs and offsets.
 *
 * @property idSize The size of block IDs, node IDs in B-trees, and file offsets.
 * @property trailerSize The size of the trailer of pages and blocks.
 * @property trailerIdOffset The offset of the block ID in the trailer.
 * @property pageEntriesSize The size of the area containing the entries of a B-tree page.
 * @property blockHeaderSize The size of the header of a block containing subnodes.
 */
internal enum class PstFormat(
    val idSize: Int,
    val trailerSize: Int,
    val trailerIdOffset: Int,
    val pageEntriesSize: Int,
    val blockHeaderSize: Int,
) {
    /** Outlook 97 to 2002 */
    ANSI(idSize = 4, trailerSize = 12, trailerIdOffset = 4, pageEntriesSize = 496, blockHeaderSize = 4) {
        override fun readId(bytes: Bytes, offset: Int): Long = bytes.uInt(offset)
    },

    /** Outlook 2003 and later */
    UNICODE(idSize = 8, trailerSize = 16, trailerIdOffset = 8, pageEntriesSize = 488, blockHeaderSize = 8) {
        override fun readId(bytes: Bytes, offset: Int): Long = bytes.long(offset)
    }, ;

    abstract fun readId(bytes: Bytes, offset: Int): Long
}
