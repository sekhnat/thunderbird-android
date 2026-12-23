package net.thunderbird.library.outlook.pst

import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Provides random access to the contents of a file.
 */
interface PstSource : Closeable {
    val size: Long

    /**
     * Reads up to [length] bytes, and returns how many bytes were read. That is less only at the end of the file.
     */
    fun read(position: Long, buffer: ByteArray, length: Int): Int
}

class FileChannelPstSource(private val channel: FileChannel) : PstSource {
    override val size: Long = channel.size()

    override fun read(position: Long, buffer: ByteArray, length: Int): Int {
        val byteBuffer = ByteBuffer.wrap(buffer, 0, length)
        while (byteBuffer.hasRemaining()) {
            if (channel.read(byteBuffer, position + byteBuffer.position()) < 0) break
        }
        return byteBuffer.position()
    }

    override fun close() = channel.close()
}
