package net.thunderbird.feature.mail.message.composer.internal.picture

import java.io.OutputStream

/**
 * Copies pictures without hidden data like the location, the camera or comments. The visible content is not changed.
 *
 * All functions return `false` if the file is not valid. The output is not usable in that case.
 */
internal object PictureMetadata {
    fun removeFromJpeg(data: ByteArray, output: OutputStream): Boolean = JpegCopy(data, output).copy()

    fun removeFromPng(data: ByteArray, output: OutputStream): Boolean = PngCopy(data, output).copy()

    /**
     * @param onFrame Called for each image of an animation.
     */
    fun removeFromGif(data: ByteArray, output: OutputStream, onFrame: () -> Unit = {}): Boolean {
        return GifCopy(data, output, onFrame).copy()
    }
}

/**
 * Copies parts of [data] from the start to the end.
 */
private abstract class PictureCopy(protected val data: ByteArray, private val output: OutputStream) {
    protected var position = 0

    fun copy(): Boolean = try {
        copyContent()
    } catch (_: IndexOutOfBoundsException) {
        // The file ends too early.
        false
    }

    protected abstract fun copyContent(): Boolean

    protected fun byteAt(index: Int): Int = data[index].toInt() and BYTE_MASK

    protected fun textAt(index: Int, length: Int): String {
        return String(data.copyOfRange(checkedEnd(index), checkedEnd(index + length)), Charsets.ISO_8859_1)
    }

    /**
     * Moves to [end], and writes everything up to there if [isKept].
     */
    protected fun advanceTo(end: Int, isKept: Boolean = true) {
        checkedEnd(end)
        if (isKept) output.write(data, position, end - position)
        position = end
    }

    protected fun write(vararg bytes: Int) = bytes.forEach { output.write(it) }

    private fun checkedEnd(end: Int): Int {
        if (end !in position..data.size) throw IndexOutOfBoundsException("Position $end of ${data.size}")
        return end
    }

    protected companion object {
        const val BYTE_MASK = 0xFF
        const val BYTE_BITS = 8
    }
}

/**
 * Only keeps the segments that are needed to display the picture. Data after the end is dropped, too. Phones store
 * videos and other versions of the picture there, which have their own hidden data.
 */
private class JpegCopy(data: ByteArray, output: OutputStream) : PictureCopy(data, output) {
    @Suppress("ReturnCount")
    override fun copyContent(): Boolean {
        if (byteAt(0) != MARKER || byteAt(1) != START_OF_IMAGE) return false
        advanceTo(MARKER_LENGTH)

        while (byteAt(position) == MARKER) {
            val marker = byteAt(position + 1)
            when {
                marker == END_OF_IMAGE -> {
                    advanceTo(position + MARKER_LENGTH)
                    return true
                }

                marker == MARKER -> advanceTo(position + 1, isKept = false)

                marker in RESTART_MARKERS || marker == TEMPORARY -> advanceTo(position + MARKER_LENGTH)

                else -> {
                    val length = (byteAt(position + 2) shl BYTE_BITS) or byteAt(position + LENGTH_END)
                    advanceTo(position + MARKER_LENGTH + length, isKept = isNeeded(marker))
                    if (marker == START_OF_SCAN) advanceTo(findEndOfScan())
                }
            }
        }
        return false
    }

    private fun isNeeded(marker: Int): Boolean = when (marker) {
        COMMENT -> false
        APP_COLOR_PROFILE -> textAt(position + SEGMENT_HEADER_LENGTH, COLOR_PROFILE_ID.length) == COLOR_PROFILE_ID
        APP_JFIF, APP_ADOBE -> true
        else -> marker !in APP_MARKERS
    }

    private fun findEndOfScan(): Int {
        var index = position
        while (true) {
            val next = if (byteAt(index) == MARKER) byteAt(index + 1) else 0
            if (next != 0 && next !in RESTART_MARKERS) return index
            index++
        }
    }

    private companion object {
        const val MARKER = 0xFF
        const val MARKER_LENGTH = 2
        const val LENGTH_END = 3
        const val SEGMENT_HEADER_LENGTH = 4
        const val START_OF_IMAGE = 0xD8
        const val END_OF_IMAGE = 0xD9
        const val START_OF_SCAN = 0xDA
        const val TEMPORARY = 0x01
        const val COMMENT = 0xFE
        const val APP_JFIF = 0xE0
        const val APP_COLOR_PROFILE = 0xE2
        const val APP_ADOBE = 0xEE
        const val COLOR_PROFILE_ID = "ICC_PROFILE"
        val APP_MARKERS = 0xE0..0xEF
        val RESTART_MARKERS = 0xD0..0xD7
    }
}

private class PngCopy(data: ByteArray, output: OutputStream) : PictureCopy(data, output) {
    @Suppress("ReturnCount")
    override fun copyContent(): Boolean {
        if (textAt(0, SIGNATURE.length) != SIGNATURE) return false
        advanceTo(SIGNATURE.length)

        while (true) {
            val length = (0 until LENGTH_BYTES).fold(0) { length, index ->
                (length shl BYTE_BITS) or byteAt(position + index)
            }
            if (length < 0) return false

            val type = textAt(position + LENGTH_BYTES, TYPE_LENGTH)
            advanceTo(position + length + CHUNK_OVERHEAD, isKept = type !in METADATA_CHUNKS)
            if (type == END_CHUNK) return true
        }
    }

    private companion object {
        const val SIGNATURE = "\u0089PNG\r\n\u001A\n"
        const val LENGTH_BYTES = 4
        const val TYPE_LENGTH = 4

        /** The length, type and checksum of a chunk. */
        const val CHUNK_OVERHEAD = 12
        const val END_CHUNK = "IEND"
        val METADATA_CHUNKS = setOf("tEXt", "zTXt", "iTXt", "eXIf", "tIME")
    }
}

private class GifCopy(
    data: ByteArray,
    output: OutputStream,
    private val onFrame: () -> Unit,
) : PictureCopy(data, output) {
    @Suppress("ReturnCount")
    override fun copyContent(): Boolean {
        if (textAt(0, SIGNATURE.length) != SIGNATURE) return false
        advanceTo(HEADER_LENGTH + colorTableLength(flags = byteAt(HEADER_FLAGS)))

        while (position < data.size) {
            when (byteAt(position)) {
                IMAGE -> copyImage()
                EXTENSION -> advanceTo(findEndOfBlocks(position + 2), isKept = isNeeded())
                else -> break
            }
        }
        // Some files don't have an end.
        write(END)
        return true
    }

    private fun copyImage() {
        val headerEnd = position + IMAGE_HEADER_LENGTH + colorTableLength(flags = byteAt(position + IMAGE_FLAGS))
        advanceTo(findEndOfBlocks(headerEnd + 1))
        onFrame()
    }

    private fun isNeeded(): Boolean = when (byteAt(position + 1)) {
        TIMING_EXTENSION -> true
        APP_EXTENSION -> textAt(position + APP_ID_START, REPEAT_APP_ID.length) == REPEAT_APP_ID
        else -> false
    }

    private fun colorTableLength(flags: Int): Int {
        return if (flags and HAS_COLOR_TABLE == 0) 0 else COLOR_LENGTH shl ((flags and COLOR_COUNT_MASK) + 1)
    }

    private fun findEndOfBlocks(start: Int): Int {
        var index = start
        while (byteAt(index) != 0) index += byteAt(index) + 1
        return index + 1
    }

    private companion object {
        const val SIGNATURE = "GIF8"
        const val HEADER_LENGTH = 13
        const val HEADER_FLAGS = 10
        const val IMAGE = 0x2C
        const val IMAGE_HEADER_LENGTH = 10
        const val IMAGE_FLAGS = 9
        const val EXTENSION = 0x21
        const val TIMING_EXTENSION = 0xF9
        const val APP_EXTENSION = 0xFF
        const val APP_ID_START = 3
        const val REPEAT_APP_ID = "NETSCAPE2.0"
        const val END = 0x3B
        const val HAS_COLOR_TABLE = 0x80
        const val COLOR_COUNT_MASK = 0x07
        const val COLOR_LENGTH = 3
    }
}
