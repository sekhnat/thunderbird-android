package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream
import java.nio.charset.Charset

internal const val TYPE_INT16 = 0x0002
internal const val TYPE_INT32 = 0x0003
internal const val TYPE_BOOLEAN = 0x000B
internal const val TYPE_OBJECT = 0x000D
internal const val TYPE_STRING8 = 0x001E
internal const val TYPE_STRING = 0x001F
internal const val TYPE_TIME = 0x0040
internal const val TYPE_BINARY = 0x0102
internal const val TYPE_MULTIPLE_BINARY = 0x1102

private const val MAX_VALUE_SIZE = 64 * 1024 * 1024

private const val TICKS_PER_MILLISECOND = 10_000L
private const val MILLISECONDS_FROM_1601_TO_1970 = 11_644_473_600_000L

/**
 * Reads values that are too large to be stored directly in a property list or table.
 */
internal class PropertyValues(
    private val database: NodeDatabase,
    private val heap: Heap,
    private val subnodes: Map<Int, Node>,
) {
    fun read(id: Int): Bytes = when {
        id == 0 -> Bytes(ByteArray(0))
        isHeapId(id) -> heap.item(id)
        else -> openData(id).readAll(MAX_VALUE_SIZE)
    }

    fun getSize(id: Int): Long = if (isHeapId(id)) read(id).size.toLong() else openData(id).size

    fun openStream(id: Int): InputStream {
        return if (isHeapId(id)) read(id).toByteArray().inputStream() else openData(id).openStream()
    }

    fun openData(id: Int): NodeData = database.openData(getSubnode(id))

    fun getSubnode(id: Int): Node = subnodes[id] ?: damaged("Subnode doesn't exist")
}

internal fun Bytes.decodeString(type: Int, charset: Charset): String {
    return toByteArray().toString(if (type == TYPE_STRING) Charsets.UTF_16LE else charset).trimEnd('\u0000')
}

/**
 * Converts the number of 100-nanosecond intervals since January 1, 1601 to the number of milliseconds since
 * January 1, 1970.
 */
internal fun Long.toEpochMilliseconds(): Long = this / TICKS_PER_MILLISECOND - MILLISECONDS_FROM_1601_TO_1970

/**
 * The opposite of [toEpochMilliseconds].
 */
internal fun Long.toFileTime(): Long = (this + MILLISECONDS_FROM_1601_TO_1970) * TICKS_PER_MILLISECOND
