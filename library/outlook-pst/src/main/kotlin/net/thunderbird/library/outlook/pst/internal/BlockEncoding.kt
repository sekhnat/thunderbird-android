package net.thunderbird.library.outlook.pst.internal

private const val HEX_RADIX = 16
private const val BYTE_MASK = 0xFF
private const val WORD_MASK = 0xFFFF

// The tables are defined in [MS-PST] section 5.1.
private val ENCODE_TABLE = parseTable(
    "41361362a8216ebbf416cc047f64e85d1ef2cb2a74c55e35d295479e962d9a88" +
        "4c7d843fdbac31b6485ff6c4d8398be7233b388ec8c1df25b120a546604e9cfb" +
        "aad35651457c550007c92b9d859b09a08fadb30f63ab894bd7a7155a716642bf" +
        "264a6b98faea7753b270052cfd593a867ece06eb827857c78d43afb41cd45bcd" +
        "e2e9274fc3087280cfb0eff5286dbe304d3492d50e3c2232e5e4f99fc2d10a81" +
        "12e1ee918376e397e6618a1779a4b7dc907a5c8c02a6ca69de501a1193b95287" +
        "58fced1d37491b6ae0293399bd6cd994f340546ff0c673b8d63e6518441fdd67" +
        "10f10c19ecae03a1147ba90bfff8a3c0a201f72ebc2468750dfeba2fb5d0da3d",
)
private val CYCLIC_TABLE = parseTable(
    "14530f56b3c87a9ceb65481716159f02cc547c83000d0c0ba262a876dbd9edc7" +
        "c5a4dcac8574d6d0a79bae9a967166c36399b8dd73928e847da55ed15d93b157" +
        "5150808952944f4e0a6bbc8d7f6e47464140440111cb033ff7f4e1a98f3c3af9" +
        "fbf0193082092ec99da08649ee6f4d6dc42d813425871b88aafc06a11238fd4c" +
        "4272641337246a757743ffe6b44b365ce4d8353d45b92cecb7312b290768a30e" +
        "697b189e2139be281a5b78f523ca2ab0af3efe048ce7e5983295d3f64ae8a6ea" +
        "e9f3d52f7020f21f0567ad5510cecde3273bdabad7c226d4911dd21c2233f8fa" +
        "f15aefcf90b68bb5bdc0bf08971e6ce261e0c6c159abbb58de5fdf60797eb28a",
)
private val DECODE_TABLE = IntArray(ENCODE_TABLE.size).also { table ->
    ENCODE_TABLE.forEachIndexed { index, value -> table[value] = index }
}

private fun parseTable(hex: String): IntArray = hex.chunked(2).map { it.toInt(HEX_RADIX) }.toIntArray()

/**
 * Outlook obfuscates the contents of blocks. This doesn't involve a key, so it isn't an encryption.
 */
internal enum class BlockEncoding(val id: Int) {
    NONE(0) {
        override fun decode(data: ByteArray, length: Int, blockId: Long) = Unit
    },

    /** [MS-PST] section 5.1 */
    PERMUTE(1) {
        override fun decode(data: ByteArray, length: Int, blockId: Long) {
            for (index in 0 until length) {
                data[index] = DECODE_TABLE[data[index].toInt() and BYTE_MASK].toByte()
            }
        }
    },

    /** [MS-PST] section 5.2 */
    CYCLIC(2) {
        override fun decode(data: ByteArray, length: Int, blockId: Long) {
            val key = blockId.toInt()
            var word = (key xor (key ushr Short.SIZE_BITS)) and WORD_MASK
            for (index in 0 until length) {
                val low = word and BYTE_MASK
                val high = word ushr Byte.SIZE_BITS
                var value = ENCODE_TABLE[(data[index] + low) and BYTE_MASK]
                value = CYCLIC_TABLE[(value + high) and BYTE_MASK]
                value = DECODE_TABLE[(value - high) and BYTE_MASK]
                data[index] = (value - low).toByte()
                word = (word + 1) and WORD_MASK
            }
        }
    }, ;

    abstract fun decode(data: ByteArray, length: Int, blockId: Long)

    companion object {
        /** The opposite of decoding [PERMUTE]. */
        fun encodePermute(data: ByteArray, offset: Int, length: Int) {
            for (index in offset until offset + length) {
                data[index] = ENCODE_TABLE[data[index].toInt() and BYTE_MASK].toByte()
            }
        }
    }
}
