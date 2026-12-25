package net.thunderbird.library.outlook.pst.internal.writer

private const val INITIAL_CAPACITY = 64

/**
 * A growing array of little-endian values.
 */
internal class ByteBuilder(capacity: Int = INITIAL_CAPACITY) {
    var array = ByteArray(capacity)
        private set
    var size = 0
        private set

    fun byte(value: Int): ByteBuilder = apply {
        ensureCapacity(Byte.SIZE_BYTES)
        array[size++] = value.toByte()
    }

    fun short(value: Int): ByteBuilder = byte(value).byte(value shr Byte.SIZE_BITS)

    fun int(value: Int): ByteBuilder = short(value).short(value shr Short.SIZE_BITS)

    fun long(value: Long): ByteBuilder = int(value.toInt()).int((value shr Int.SIZE_BITS).toInt())

    fun bytes(value: ByteArray, length: Int = value.size): ByteBuilder = apply {
        ensureCapacity(length)
        value.copyInto(array, size, 0, length)
        size += length
    }

    /** Adds zeros until the given size is reached. */
    fun padTo(newSize: Int): ByteBuilder = apply {
        ensureCapacity(newSize - size)
        array.fill(0, size, newSize)
        size = newSize
    }

    fun clear() {
        size = 0
    }

    fun toByteArray(): ByteArray = array.copyOf(size)

    private fun ensureCapacity(count: Int) {
        if (size + count > array.size) array = array.copyOf(maxOf(array.size * 2, size + count))
    }
}

internal inline fun buildBytes(build: ByteBuilder.() -> Unit): ByteArray = ByteBuilder().apply(build).toByteArray()

internal fun ByteArray.setShort(offset: Int, value: Int) {
    this[offset] = value.toByte()
    this[offset + 1] = (value shr Byte.SIZE_BITS).toByte()
}

internal fun ByteArray.setInt(offset: Int, value: Int) {
    setShort(offset, value)
    setShort(offset + Short.SIZE_BYTES, value shr Short.SIZE_BITS)
}

internal fun ByteArray.setLong(offset: Int, value: Long) {
    setInt(offset, value.toInt())
    setInt(offset + Int.SIZE_BYTES, (value shr Int.SIZE_BITS).toInt())
}
