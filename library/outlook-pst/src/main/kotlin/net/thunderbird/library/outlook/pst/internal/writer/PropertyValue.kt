package net.thunderbird.library.outlook.pst.internal.writer

import net.thunderbird.library.outlook.pst.internal.TYPE_BINARY
import net.thunderbird.library.outlook.pst.internal.TYPE_BOOLEAN
import net.thunderbird.library.outlook.pst.internal.TYPE_INT32
import net.thunderbird.library.outlook.pst.internal.TYPE_OBJECT
import net.thunderbird.library.outlook.pst.internal.TYPE_STRING
import net.thunderbird.library.outlook.pst.internal.TYPE_TIME
import net.thunderbird.library.outlook.pst.internal.toFileTime

internal const val TYPE_INT64 = 0x0014
internal const val TYPE_MULTIPLE_INT32 = 0x1003

/**
 * The value of a property that is written to a file.
 */
internal sealed interface PropertyValue {
    val type: Int

    /** Up to 4 bytes. */
    class Small(override val type: Int, val value: Int) : PropertyValue

    /** 8 bytes. */
    class Large(override val type: Int, val value: Long) : PropertyValue

    class Data(override val type: Int, val value: ByteArray) : PropertyValue

    /** The data was already written as a subnode. */
    class Subnode(override val type: Int, val nodeId: Int) : PropertyValue
}

internal fun intValue(value: Int) = PropertyValue.Small(TYPE_INT32, value)

internal fun booleanValue(value: Boolean) = PropertyValue.Small(TYPE_BOOLEAN, if (value) 1 else 0)

internal fun stringValue(value: String) = PropertyValue.Data(TYPE_STRING, value.toByteArray(Charsets.UTF_16LE))

internal fun binaryValue(value: ByteArray) = PropertyValue.Data(TYPE_BINARY, value)

internal fun timeValue(epochMilliseconds: Long) = PropertyValue.Large(TYPE_TIME, epochMilliseconds.toFileTime())

/** Refers to a subnode containing a message. */
internal fun objectValue(nodeId: Int, size: Int) = PropertyValue.Data(TYPE_OBJECT, buildBytes { int(nodeId).int(size) })
