package net.thunderbird.library.outlook.pst.internal

private const val LOAD_FACTOR = 0.75f

internal class LruCache<K, V>(private val maxSize: Int) : LinkedHashMap<K, V>(maxSize, LOAD_FACTOR, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxSize
}
