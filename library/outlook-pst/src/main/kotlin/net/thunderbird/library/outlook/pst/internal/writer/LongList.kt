package net.thunderbird.library.outlook.pst.internal.writer

private const val INITIAL_CAPACITY = 16

/**
 * A list that needs less memory than a list of objects.
 */
internal class LongList {
    private var array = LongArray(INITIAL_CAPACITY)
    var size = 0
        private set

    operator fun get(index: Int): Long = array[index]

    operator fun set(index: Int, value: Long) {
        array[index] = value
    }

    fun add(value: Long) {
        if (size == array.size) array = array.copyOf(size * 2)
        array[size++] = value
    }

    fun addAll(other: LongList) = repeat(other.size) { add(other[it]) }
}
