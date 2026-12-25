package net.thunderbird.library.outlook.pst

import net.thunderbird.library.outlook.pst.internal.TYPE_TIME

/**
 * Creates the structures of a ".msg" file. See [MS-OXMSG].
 */
internal fun TestMessage.toStorage(headerSize: Int = 32): TestEntry.Storage {
    val recipientStorages = recipients.mapIndexed { index, recipient ->
        "__recip_version1.0_#%08X".format(index) to recipient.toStorage(headerSize = 8)
    }
    val attachmentStorages = attachments.mapIndexed { index, attachment ->
        val message = attachment.message?.let { "__substg1.0_3701000D" to it.toStorage(headerSize = 24) }
        "__attach_version1.0_#%08X".format(index) to
            attachment.properties.toStorage(headerSize = 8, listOfNotNull(message))
    }
    return properties.toStorage(headerSize, recipientStorages + attachmentStorages)
}

private fun Map<Int, TestValue>.toStorage(
    headerSize: Int,
    children: List<Pair<String, TestEntry>> = emptyList(),
): TestEntry.Storage {
    val (small, large) = toList().partition { (_, value) -> value.isInline || value.type == TYPE_TIME }
    val propertyStream = bytes {
        repeat(headerSize) { byte(0) }
        small.forEach { (id, value) ->
            short(value.type)
            short(id)
            int(6)
            bytes(value.data.copyOf(8))
        }
    }
    val valueStreams = large.map { (id, value) ->
        "__substg1.0_%04X%04X".format(id, value.type) to
            TestEntry.Stream(value.data)
    }
    return TestEntry.Storage(
        (children + valueStreams + ("__properties_version1.0" to TestEntry.Stream(propertyStream))).toMap(),
    )
}

internal fun ByteArray.toSource(): PstSource = object : PstSource {
    override val size: Long = this@toSource.size.toLong()

    override fun read(position: Long, buffer: ByteArray, length: Int): Int {
        val count = minOf(length.toLong(), size - position).coerceAtLeast(0).toInt()
        if (count > 0) copyInto(buffer, 0, position.toInt(), position.toInt() + count)
        return count
    }

    override fun close() = Unit
}
