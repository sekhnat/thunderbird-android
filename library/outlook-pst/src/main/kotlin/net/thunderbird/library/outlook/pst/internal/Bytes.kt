package net.thunderbird.library.outlook.pst.internal

import net.thunderbird.library.outlook.pst.PstException

private const val BYTE_MASK = 0xFF
private const val INT_MASK = 0xFFFFFFFFL

/**
 * A part of a byte array containing little-endian values. Everything read from a file is untrusted, so accessing data
 * outside of the bounds is reported as [PstException.Damaged].
 */
internal class Bytes(private val array: ByteArray, private val start: Int = 0, val size: Int = array.size) {
    fun uByte(offset: Int): Int {
        checkBounds(offset, Byte.SIZE_BYTES)
        return array[start + offset].toInt() and BYTE_MASK
    }

    fun uShort(offset: Int): Int = uByte(offset) or (uByte(offset + 1) shl Byte.SIZE_BITS)

    fun int(offset: Int): Int = uShort(offset) or (uShort(offset + Short.SIZE_BYTES) shl Short.SIZE_BITS)

    fun uInt(offset: Int): Long = int(offset).toLong() and INT_MASK

    fun long(offset: Int): Long = uInt(offset) or (int(offset + Int.SIZE_BYTES).toLong() shl Int.SIZE_BITS)

    fun slice(offset: Int, size: Int): Bytes {
        checkBounds(offset, size)
        return Bytes(array, start + offset, size)
    }

    fun toByteArray(): ByteArray = array.copyOfRange(start, start + size)

    private fun checkBounds(offset: Int, count: Int) {
        if (offset < 0 || count < 0 || offset > size - count) damaged("Data is too short")
    }
}

internal fun damaged(message: String): Nothing = throw PstException.Damaged(message)

/**
 * Throws [PstException.Damaged] if a value read from the file isn't plausible.
 */
internal inline fun checkData(value: Boolean, message: () -> String) {
    if (!value) damaged(message())
}
