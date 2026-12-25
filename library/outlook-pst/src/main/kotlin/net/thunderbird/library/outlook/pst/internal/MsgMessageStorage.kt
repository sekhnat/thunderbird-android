package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream
import java.nio.charset.Charset

private const val PROPERTY_STREAM_NAME = "__properties_version1.0"
private const val VALUE_STREAM_PREFIX = "__SUBSTG1.0_"
private const val RECIPIENT_PREFIX = "__RECIP_VERSION1.0_#"
private const val ATTACHMENT_PREFIX = "__ATTACH_VERSION1.0_#"
private const val EMBEDDED_MESSAGE_NAME = "__substg1.0_3701000D"

private const val FILE_HEADER_SIZE = 32
private const val EMBEDDED_MESSAGE_HEADER_SIZE = 24
private const val OBJECT_HEADER_SIZE = 8
private const val PROPERTY_SIZE = 16
private const val PROPERTY_ID_OFFSET = 2
private const val PROPERTY_VALUE_OFFSET = 8

private const val HEX_RADIX = 16
private const val TAG_LENGTH = 8
private const val TYPE_MASK = 0xFFFFL

/**
 * A message in a ".msg" file. See [MS-OXMSG].
 */
internal class MsgMessageStorage(
    private val storage: CompoundStorage,
    headerSize: Int = FILE_HEADER_SIZE,
) : MessageStorage {
    override val properties = MsgProperties(storage, headerSize)

    override fun forEachRecipient(action: (PropertyRow) -> Unit) {
        getObjects(RECIPIENT_PREFIX).forEach { action(MsgProperties(it, OBJECT_HEADER_SIZE)) }
    }

    override fun readAttachments(): List<AttachmentStorage> = getObjects(ATTACHMENT_PREFIX).map(::MsgAttachmentStorage)

    /** The names end with the number of the object. */
    private fun getObjects(prefix: String): List<CompoundStorage> {
        return storage.children.filterKeys { it.startsWith(prefix) }.toSortedMap().values
            .filterIsInstance<CompoundStorage>()
    }
}

private class MsgAttachmentStorage(private val storage: CompoundStorage) : AttachmentStorage {
    override val properties = MsgProperties(storage, OBJECT_HEADER_SIZE)

    /** Objects of other programs consist of multiple files, so they can't be opened on their own. */
    override fun openObject(): InputStream? = null

    override fun readMessage(): MessageStorage? {
        return storage.getStorage(EMBEDDED_MESSAGE_NAME)?.let { MsgMessageStorage(it, EMBEDDED_MESSAGE_HEADER_SIZE) }
    }
}

/**
 * Small values are stored in a list, and each of the larger ones in a separate stream.
 */
internal class MsgProperties(storage: CompoundStorage, private val headerSize: Int) : ObjectProperties {
    private val smallValues: Map<Int, SmallValue> =
        storage.getStream(PROPERTY_STREAM_NAME)?.readAll()?.let(::readSmallValues).orEmpty()

    /** The names consist of the ID and the type of the property. */
    private val largeValues: Map<Int, LargeValue> = buildMap {
        storage.children.forEach { (name, entry) ->
            val tag = name.takeIf { it.startsWith(VALUE_STREAM_PREFIX) }
                ?.removePrefix(VALUE_STREAM_PREFIX)
                ?.takeIf { it.length == TAG_LENGTH }
                ?.toLongOrNull(HEX_RADIX)
            if (tag != null) {
                val type = (tag and TYPE_MASK).toInt()
                put((tag shr Short.SIZE_BITS).toInt(), LargeValue(type, entry as? CompoundStream))
            }
        }
    }

    private fun readSmallValues(stream: Bytes): Map<Int, SmallValue> = buildMap {
        for (offset in headerSize..stream.size - PROPERTY_SIZE step PROPERTY_SIZE) {
            val type = stream.uShort(offset)
            put(
                stream.uShort(offset + PROPERTY_ID_OFFSET),
                SmallValue(type, stream.long(offset + PROPERTY_VALUE_OFFSET)),
            )
        }
    }

    override fun getType(id: Int): Int? = largeValues[id]?.type ?: smallValues[id]?.type

    override fun getInt(id: Int): Int? = smallValues[id]?.let { property ->
        when (property.type) {
            TYPE_INT32 -> property.value.toInt()
            TYPE_INT16 -> property.value.toShort().toInt()
            else -> null
        }
    }

    override fun getTime(id: Int): Long? = smallValues[id]
        ?.takeIf { it.type == TYPE_TIME && it.value > 0 }
        ?.value
        ?.toEpochMilliseconds()

    override fun getBinary(id: Int): ByteArray? = getStream(id, TYPE_BINARY)?.readAll()?.toByteArray()

    override fun getString(id: Int, charset: Charset): String? = largeValues[id]?.let { property ->
        when (property.type) {
            TYPE_STRING, TYPE_STRING8 -> property.stream?.readAll()?.decodeString(property.type, charset)
            else -> null
        }
    }

    override fun openStream(id: Int): InputStream? = getStream(id, TYPE_BINARY)?.openStream()

    private fun getStream(id: Int, type: Int): CompoundStream? = largeValues[id]?.takeIf { it.type == type }?.stream

    private class SmallValue(val type: Int, val value: Long)

    private class LargeValue(val type: Int, val stream: CompoundStream?)
}
