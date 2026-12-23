package net.thunderbird.library.outlook.pst.internal

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

private const val DEFAULT_CODEPAGE = 1252

private val IGNORED_DESTINATIONS = setOf(
    "colortbl", "footer", "footerf", "footerl", "footerr", "header", "headerf", "headerl", "headerr", "info", "object",
    "pict", "stylesheet",
)

private val TEXT_CHARACTERS = mapOf(
    "par" to "\r\n",
    "line" to "\r\n",
    "tab" to "\t",
    "cell" to "\t",
    "row" to "\r\n",
    "lquote" to "\u2018",
    "rquote" to "\u2019",
    "ldblquote" to "\u201C",
    "rdblquote" to "\u201D",
    "bullet" to "\u2022",
    "endash" to "\u2013",
    "emdash" to "\u2014",
)

private val SYMBOL_CHARACTERS = mapOf('~' to "\u00A0", '_' to "\u00AD", '\\' to "\\", '{' to "{", '}' to "}")

/**
 * @property isHtml Whether the text is the HTML code that was hidden in the RTF document.
 */
internal data class RtfContent(val text: String, val isHtml: Boolean)

/**
 * Extracts the original HTML code from an RTF document, see [MS-OXRTFEX]. If it wasn't created from HTML, the text
 * without formatting is returned.
 */
@Suppress("TooManyFunctions")
internal class RtfConverter private constructor(data: ByteArray) {
    private val tokenizer = RtfTokenizer(data)
    private val output = StringBuilder()
    private val pendingBytes = ByteArrayOutputStream()

    private val outerGroups = ArrayDeque<Group>()
    private var group = Group()
    private var isHtml = false
    private var documentCodepage = DEFAULT_CODEPAGE
    private val fontCodepages = mutableMapOf<Int, Int>()
    private var definedFont = 0
    private var remainingReplacementCharacters = 0

    private fun convert(): RtfContent {
        while (true) {
            when (val token = tokenizer.next() ?: break) {
                RtfToken.GroupStart -> startGroup()
                RtfToken.GroupEnd -> endGroup()
                is RtfToken.Text -> addByte(token.byte)
                is RtfToken.ControlSymbol -> handleSymbol(token.symbol)
                is RtfToken.ControlWord -> handleWord(token)
            }
        }
        flushBytes()
        return RtfContent(output.toString().trimEnd('\u0000'), isHtml)
    }

    private fun startGroup() {
        flushBytes()
        remainingReplacementCharacters = 0
        outerGroups.addLast(group)
        group = group.createChild()
    }

    private fun endGroup() {
        flushBytes()
        remainingReplacementCharacters = 0
        outerGroups.removeLastOrNull()?.let { group = it }
    }

    private fun handleSymbol(symbol: Char) {
        if (symbol == '*') {
            group.isOptional = true
        } else {
            SYMBOL_CHARACTERS[symbol]?.let(::addText)
        }
    }

    private fun handleWord(word: RtfToken.ControlWord) {
        if (group.isOptional) {
            startOptionalDestination(word)
            return
        }

        when (word.name) {
            "fonttbl" -> group.destination = Destination.FONTS
            in IGNORED_DESTINATIONS -> group.destination = Destination.IGNORED
            "bin" -> tokenizer.skip(word.parameter ?: 0)
            "htmlrtf" -> setRtfOnly(word.parameter != 0)
            else -> if (!handleDocumentWord(word) && !handleFontWord(word)) handleTextWord(word)
        }
    }

    private fun startOptionalDestination(word: RtfToken.ControlWord) {
        group.isOptional = false
        val canContainHtml = isHtml && group.destination == Destination.BODY
        group.destination = when {
            word.name == "htmltag" && canContainHtml -> Destination.HTML_TAG
            else -> Destination.IGNORED
        }
    }

    private fun setRtfOnly(isRtfOnly: Boolean) {
        flushBytes()
        group.isRtfOnly = isRtfOnly && isHtml
    }

    private fun handleDocumentWord(word: RtfToken.ControlWord): Boolean {
        when (word.name) {
            "fromhtml" -> isHtml = word.parameter != 0
            "ansicpg" -> documentCodepage = word.parameter ?: DEFAULT_CODEPAGE
            "uc" -> group.replacementCharacterCount = word.parameter ?: 1
            else -> return false
        }
        return true
    }

    private fun handleFontWord(word: RtfToken.ControlWord): Boolean {
        when (word.name) {
            "f" -> {
                flushBytes()
                definedFont = word.parameter ?: 0
                group.font = definedFont
            }

            "fcharset" -> word.parameter?.let(::codepageForFontCharset)?.let { fontCodepages[definedFont] = it }

            else -> return false
        }
        return true
    }

    private fun handleTextWord(word: RtfToken.ControlWord) {
        if (word.name == "u") {
            remainingReplacementCharacters = 0
            addText((word.parameter ?: 0).toChar().toString())
            remainingReplacementCharacters = group.replacementCharacterCount
        } else {
            TEXT_CHARACTERS[word.name]?.let(::addText)
        }
    }

    private fun addByte(byte: Byte) {
        when {
            remainingReplacementCharacters > 0 -> remainingReplacementCharacters--
            group.isVisible -> pendingBytes.write(byte.toInt())
        }
    }

    private fun addText(text: String) {
        when {
            remainingReplacementCharacters > 0 -> remainingReplacementCharacters--

            group.isVisible -> {
                flushBytes()
                output.append(text)
            }
        }
    }

    private fun flushBytes() {
        if (pendingBytes.size() == 0) return
        output.append(pendingBytes.toByteArray().toString(getCharset()))
        pendingBytes.reset()
    }

    private fun getCharset(): Charset {
        return fontCodepages[group.font]?.let(::charsetForCodepage)
            ?: charsetForCodepage(documentCodepage)
            ?: Charsets.ISO_8859_1
    }

    private enum class Destination { BODY, HTML_TAG, FONTS, IGNORED }

    private class Group(
        var destination: Destination = Destination.BODY,
        var isRtfOnly: Boolean = false,
        var font: Int = 0,
        var replacementCharacterCount: Int = 1,
    ) {
        /** Whether the next word is the name of a destination that can be unknown. */
        var isOptional: Boolean = false

        val isVisible: Boolean
            get() = destination == Destination.HTML_TAG || (destination == Destination.BODY && !isRtfOnly)

        fun createChild() = Group(destination, isRtfOnly, font, replacementCharacterCount)
    }

    companion object {
        fun convert(data: ByteArray): RtfContent = RtfConverter(data).convert()
    }
}
