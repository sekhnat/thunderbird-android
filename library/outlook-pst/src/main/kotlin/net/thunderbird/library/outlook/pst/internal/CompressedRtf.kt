package net.thunderbird.library.outlook.pst.internal

private const val HEADER_SIZE = 16
private const val RAW_SIZE_OFFSET = 4
private const val TYPE_OFFSET = 8
private const val TYPE_COMPRESSED = 0x75465A4C // LZFu
private const val TYPE_UNCOMPRESSED = 0x414C454D // MELA
private const val MAX_RAW_SIZE = 64 * 1024 * 1024

private const val DICTIONARY_SIZE = 4096
private const val LENGTH_BITS = 4
private const val LENGTH_MASK = 0xF
private const val MIN_LENGTH = 2

private const val INITIAL_DICTIONARY =
    "{\\rtf1\\ansi\\mac\\deff0\\deftab720{\\fonttbl;}{\\f0\\fnil \\froman \\fswiss \\fmodern \\fscript " +
        "\\fdecor MS Sans SerifSymbolArialTimes New RomanCourier{\\colortbl\\red0\\green0\\blue0\r\n" +
        "\\par \\pard\\plain\\f0\\fs20\\b\\i\\u\\tab\\tx"

/**
 * Unpacks the format used to store formatted text. See [MS-OXRTFCP].
 */
internal object CompressedRtf {
    fun decompress(data: ByteArray): ByteArray {
        val bytes = Bytes(data)
        val rawSize = bytes.int(RAW_SIZE_OFFSET)
        return when (bytes.int(TYPE_OFFSET)) {
            TYPE_UNCOMPRESSED -> data.copyOfRange(HEADER_SIZE.coerceAtMost(data.size), data.size)

            TYPE_COMPRESSED -> {
                checkData(rawSize in 0..MAX_RAW_SIZE) { "Formatted text is too large" }
                Decompressor(bytes, rawSize).decompress()
            }

            else -> damaged("Unknown type of formatted text")
        }
    }

    private class Decompressor(private val input: Bytes, private val rawSize: Int) {
        private val dictionary = ByteArray(DICTIONARY_SIZE)
        private var writePosition = INITIAL_DICTIONARY.length
        private var inputPosition = HEADER_SIZE
        private var output = ByteArray(minOf(rawSize, input.size * 2))
        private var outputSize = 0

        fun decompress(): ByteArray {
            INITIAL_DICTIONARY.toByteArray(Charsets.US_ASCII).copyInto(dictionary)
            var isAtEnd = false
            while (!isAtEnd && outputSize < rawSize) {
                isAtEnd = !decompressRun(flags = input.uByte(inputPosition++))
            }
            return output.copyOf(outputSize)
        }

        /** Returns `false` if this was the last run. */
        private fun decompressRun(flags: Int): Boolean {
            var bit = 0
            var isAtEnd = false
            while (!isAtEnd && bit < Byte.SIZE_BITS && outputSize < rawSize) {
                if (flags and (1 shl bit) == 0) {
                    write(input.uByte(inputPosition++).toByte())
                } else {
                    isAtEnd = !copyReference()
                }
                bit++
            }
            return !isAtEnd
        }

        private fun copyReference(): Boolean {
            val reference = (input.uByte(inputPosition) shl Byte.SIZE_BITS) or input.uByte(inputPosition + 1)
            inputPosition += 2
            val offset = reference ushr LENGTH_BITS
            if (offset == writePosition) return false

            repeat((reference and LENGTH_MASK) + MIN_LENGTH) { index ->
                write(dictionary[(offset + index) % DICTIONARY_SIZE])
            }
            return true
        }

        private fun write(byte: Byte) {
            dictionary[writePosition] = byte
            writePosition = (writePosition + 1) % DICTIONARY_SIZE
            if (outputSize < rawSize) {
                if (outputSize == output.size) {
                    output = output.copyOf(minOf(rawSize, output.size * 2 + 1))
                }
                output[outputSize++] = byte
            }
        }
    }
}
