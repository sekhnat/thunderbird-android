package net.thunderbird.library.outlook.pst.internal

import net.thunderbird.library.outlook.pst.PstException
import net.thunderbird.library.outlook.pst.PstSource

private const val HEADER_SIZE = 564
private const val MAGIC = 0x4E444221 // !BDN
private const val MAGIC_CLIENT = 0x4D53 // SM
private const val MAGIC_CLIENT_OFFSET = 8
private const val VERSION_OFFSET = 10

private const val VERSION_ANSI_MIN = 14
private const val VERSION_ANSI_MAX = 15
private const val VERSION_UNICODE = 23

private const val ANSI_NODE_TREE_OFFSET = 188
private const val ANSI_BLOCK_TREE_OFFSET = 196
private const val ANSI_ENCODING_OFFSET = 461

private const val UNICODE_NODE_TREE_OFFSET = 224
private const val UNICODE_BLOCK_TREE_OFFSET = 240
private const val UNICODE_ENCODING_OFFSET = 513

/**
 * [MS-PST] section 2.2.2.6
 *
 * @property nodeTreePosition The file offset of the root page of the B-tree containing the nodes.
 * @property blockTreePosition The file offset of the root page of the B-tree containing the blocks.
 */
internal data class PstHeader(
    val format: PstFormat,
    val encoding: BlockEncoding,
    val nodeTreePosition: Long,
    val blockTreePosition: Long,
) {
    companion object {
        fun read(source: PstSource): PstHeader {
            val buffer = ByteArray(HEADER_SIZE)
            val size = source.read(position = 0, buffer, HEADER_SIZE)
            val bytes = Bytes(buffer)
            if (size < HEADER_SIZE || bytes.int(0) != MAGIC || bytes.uShort(MAGIC_CLIENT_OFFSET) != MAGIC_CLIENT) {
                throw PstException.NotPstFile("The file doesn't start with the header of a PST file")
            }

            return when (val version = bytes.uShort(VERSION_OFFSET)) {
                in VERSION_ANSI_MIN..VERSION_ANSI_MAX -> PstHeader(
                    format = PstFormat.ANSI,
                    encoding = readEncoding(bytes, ANSI_ENCODING_OFFSET),
                    nodeTreePosition = bytes.uInt(ANSI_NODE_TREE_OFFSET),
                    blockTreePosition = bytes.uInt(ANSI_BLOCK_TREE_OFFSET),
                )

                VERSION_UNICODE -> PstHeader(
                    format = PstFormat.UNICODE,
                    encoding = readEncoding(bytes, UNICODE_ENCODING_OFFSET),
                    nodeTreePosition = bytes.long(UNICODE_NODE_TREE_OFFSET),
                    blockTreePosition = bytes.long(UNICODE_BLOCK_TREE_OFFSET),
                )

                else -> throw PstException.Unsupported("Unsupported version: $version")
            }
        }

        private fun readEncoding(bytes: Bytes, offset: Int): BlockEncoding {
            val id = bytes.uByte(offset)
            return BlockEncoding.entries.find { it.id == id }
                ?: throw PstException.Unsupported("Unsupported encoding: $id")
        }
    }
}
