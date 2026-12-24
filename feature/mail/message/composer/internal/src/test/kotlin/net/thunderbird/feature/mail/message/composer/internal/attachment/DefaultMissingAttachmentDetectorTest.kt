package net.thunderbird.feature.mail.message.composer.internal.attachment

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test

class DefaultMissingAttachmentDetectorTest {
    private val testSubject = DefaultMissingAttachmentDetector()

    @Test
    fun `should find words that mention an attachment`() {
        val texts = listOf(
            "Please find attached the report.",
            "See attachment",
            "The ATTACHMENTS are large.",
            "Hi,\r\n\r\nenclosed: the invoice\r\n",
            "See the attached.",
        )

        for (text in texts) {
            assertThat(testSubject.mentionsAttachment(text), name = text).isTrue()
        }
    }

    @Test
    fun `should not find other words`() {
        val texts = listOf("", "Hello", "I attach great importance to it.", "It came unattached.", "An enclosure")

        for (text in texts) {
            assertThat(testSubject.mentionsAttachment(text), name = text).isFalse()
        }
    }

    @Test
    fun `should ignore quoted text and signature`() {
        val quote = "> The report is attached.\r\n> > See attachment"
        val text = "Thanks!\r\n\r\n$quote\r\n-- \r\nFiles attached by me are safe."

        assertThat(testSubject.mentionsAttachment(text)).isFalse()
    }

    @Test
    fun `should find words after quoted text`() {
        assertThat(testSubject.mentionsAttachment("> Where is it?\nIt is attached.")).isTrue()
    }
}
