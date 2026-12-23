package net.thunderbird.library.outlook.pst.internal

private const val HEX_RADIX = 16
private const val MAX_PARAMETER_DIGITS = 9

internal sealed interface RtfToken {
    data object GroupStart : RtfToken
    data object GroupEnd : RtfToken

    /** A character in the charset of the current font. Some characters consist of multiple bytes. */
    data class Text(val byte: Byte) : RtfToken

    data class ControlWord(val name: String, val parameter: Int?) : RtfToken
    data class ControlSymbol(val symbol: Char) : RtfToken
}

internal class RtfTokenizer(private val data: ByteArray) {
    private var position = 0

    fun next(): RtfToken? {
        // Line breaks have no meaning.
        while (peek() == '\r' || peek() == '\n') position++

        return when (val char = peek()) {
            null -> null
            '{' -> RtfToken.GroupStart.also { position++ }
            '}' -> RtfToken.GroupEnd.also { position++ }
            '\\' -> readControl()
            else -> RtfToken.Text(char.code.toByte()).also { position++ }
        }
    }

    /** Ignores binary data. */
    fun skip(count: Int) {
        position = (position.toLong() + count.coerceAtLeast(0)).coerceAtMost(data.size.toLong()).toInt()
    }

    private fun readControl(): RtfToken? {
        position++
        val char = peek()
        return when {
            char == null -> null

            char.isAsciiLetter() -> readControlWord()

            else -> {
                position++
                if (char == '\'') readHexCharacter() else RtfToken.ControlSymbol(char)
            }
        }
    }

    private fun readHexCharacter(): RtfToken {
        val hex = String(data, position, minOf(2, data.size - position), Charsets.ISO_8859_1)
        position += hex.length
        return RtfToken.Text(hex.toIntOrNull(HEX_RADIX)?.toByte() ?: '?'.code.toByte())
    }

    private fun readControlWord(): RtfToken {
        val name = readWhile { it.isAsciiLetter() }
        val sign = if (peek() == '-') "-".also { position++ } else ""
        val digits = readWhile { it in '0'..'9' }
        if (peek() == ' ') position++
        return RtfToken.ControlWord(name, (sign + digits.take(MAX_PARAMETER_DIGITS)).toIntOrNull())
    }

    private inline fun readWhile(predicate: (Char) -> Boolean): String {
        val start = position
        while (peek()?.let(predicate) == true) position++
        return String(data, start, position - start, Charsets.ISO_8859_1)
    }

    private fun peek(): Char? = if (position < data.size) data[position].toUByte().toInt().toChar() else null

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'
}
