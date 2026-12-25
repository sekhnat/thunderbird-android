package net.thunderbird.library.outlook.pst

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Receives the contents of a file.
 */
fun interface PstTarget {
    /**
     * Writes the first [length] bytes of [buffer]. Positions only increase, except for the beginning of the file, which
     * is written at the end.
     */
    fun write(position: Long, buffer: ByteArray, length: Int)
}

class FileChannelPstTarget(private val channel: FileChannel) : PstTarget {
    override fun write(position: Long, buffer: ByteArray, length: Int) {
        val byteBuffer = ByteBuffer.wrap(buffer, 0, length)
        while (byteBuffer.hasRemaining()) {
            channel.write(byteBuffer, position + byteBuffer.position())
        }
    }
}
