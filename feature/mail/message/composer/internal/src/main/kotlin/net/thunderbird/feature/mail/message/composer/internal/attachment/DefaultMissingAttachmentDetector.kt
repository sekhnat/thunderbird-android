package net.thunderbird.feature.mail.message.composer.internal.attachment

import net.thunderbird.feature.mail.message.composer.attachment.MissingAttachmentDetector

private val ATTACHMENT_WORDS = Regex("\\b(attached|attachments?|enclosed)\\b", RegexOption.IGNORE_CASE)
private const val QUOTE_PREFIX = ">"
private const val SIGNATURE_SEPARATOR = "--"

internal class DefaultMissingAttachmentDetector : MissingAttachmentDetector {
    override fun mentionsAttachment(text: String): Boolean {
        return text.lineSequence()
            .map { it.trim() }
            .takeWhile { it != SIGNATURE_SEPARATOR }
            .filterNot { it.startsWith(QUOTE_PREFIX) }
            .any { ATTACHMENT_WORDS.containsMatchIn(it) }
    }
}
