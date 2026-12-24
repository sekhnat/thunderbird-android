package net.thunderbird.feature.mail.message.composer.attachment

/**
 * Finds out whether the user has probably forgotten to attach a file.
 */
interface MissingAttachmentDetector {
    /**
     * Whether the text mentions an attachment. Only English is supported.
     *
     * @param text The text of the message as plain text. Quoted text and the signature are ignored.
     */
    fun mentionsAttachment(text: String): Boolean
}
