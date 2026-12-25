package net.thunderbird.library.outlook.pst.internal.writer

import java.util.zip.CRC32

private const val WORD_MASK = 0xFFFF

/** After processing these bytes, the state of [CRC32] is zero. */
private val INITIAL_BYTES = ByteArray(Int.SIZE_BYTES) { -1 }

/**
 * Calculates a checksum that starts with zero and isn't inverted at the end, unlike the usual one. See [MS-PST]
 * section 5.3.
 */
internal fun calculateChecksum(data: ByteArray, offset: Int, length: Int): Int {
    val crc = CRC32()
    crc.update(INITIAL_BYTES)
    crc.update(data, offset, length)
    return crc.value.toInt().inv()
}

/**
 * Calculates the signature of a block or page. See [MS-PST] section 5.5.
 */
internal fun calculateSignature(position: Long, id: Long): Int {
    val value = (position xor id).toInt()
    return ((value ushr Short.SIZE_BITS) xor value) and WORD_MASK
}
