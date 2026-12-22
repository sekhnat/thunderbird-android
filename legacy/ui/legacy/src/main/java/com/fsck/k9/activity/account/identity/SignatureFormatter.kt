package com.fsck.k9.activity.account.identity

import net.thunderbird.feature.mail.message.composer.richtext.RichTextHtmlConverter

/**
 * How a signature is edited.
 */
enum class SignatureEditMode {
    PLAIN_TEXT,

    /** The signature is displayed the way it will look, and is formatted using a toolbar. */
    FORMATTED,

    HTML_SOURCE,
}

/**
 * Converts signatures when the user switches between plain text and HTML.
 */
internal class SignatureFormatter(private val converter: RichTextHtmlConverter) {
    fun selectEditMode(signature: String, isHtml: Boolean, preferHtmlSource: Boolean): SignatureEditMode = when {
        !isHtml -> SignatureEditMode.PLAIN_TEXT
        preferHtmlSource || !canFormat(signature) -> SignatureEditMode.HTML_SOURCE
        else -> SignatureEditMode.FORMATTED
    }

    /**
     * Whether the signature can be edited without HTML, i.e. doesn't use anything that would be lost, like tables,
     * images or colors.
     */
    fun canFormat(signature: String): Boolean = converter.isFullySupported(signature)

    /**
     * Keeps text that already contains HTML, because it was probably pasted before switching to HTML.
     */
    fun convertToHtml(signature: String): String {
        return if (HTML_TAG_REGEX.containsMatchIn(signature)) signature else converter.toHtml(signature)
    }

    /**
     * Keeps HTML that can't be converted without losing something.
     */
    fun convertToPlainText(signature: String): String {
        return if (canFormat(signature)) converter.toPlainText(converter.fromHtml(signature)) else signature
    }

    private companion object {
        val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][a-zA-Z0-9]*(\s[^<>]*)?/?>""")
    }
}
