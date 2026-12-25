package net.thunderbird.app.common.feature.mail.messagefile

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFailure
import assertk.assertions.isInstanceOf
import com.fsck.k9.mail.Body
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeUtility
import com.fsck.k9.mail.internet.SizeAware
import java.io.File
import net.thunderbird.app.common.feature.mail.outlookimport.OutlookMessageConverter
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.exception.MessagingException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val LINE_BREAK = Regex("\r?\n")

class MessageFileParserTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val logger = TestLogger()
    private val testSubject = MessageFileParser(
        messageConverter = OutlookMessageConverter(logger, getMimeTypeByExtension = { "application/octet-stream" }),
        logger = logger,
    )

    @Test
    fun `simple message`() {
        val message = parse(
            """
            From: Alice <alice@example.com>
            To: Bob <bob@example.com>
            Subject: =?UTF-8?Q?Gr=C3=BC=C3=9Fe?=
            Date: Thu, 24 Dec 2026 10:00:00 +0000
            Content-Type: text/plain; charset=utf-8
            Content-Transfer-Encoding: 8bit

            Äpfel
            """.trimIndent(),
        )

        assertThat(message.from.single().address).isEqualTo("alice@example.com")
        assertThat(message.subject).isEqualTo("Grüße")
        assertThat(message.body.readText()).isEqualTo("Äpfel")
    }

    @Test
    fun `message with attachments`() {
        val message = parse(
            """
            Subject: Test
            Content-Type: multipart/mixed; boundary="b"

            --b
            Content-Type: text/plain

            Text
            --b
            Content-Type: application/octet-stream; name="file.bin"
            Content-Disposition: attachment; filename="file.bin"
            Content-Transfer-Encoding: base64

            AAEC
            --b
            Content-Type: message/rfc822
            Content-Disposition: attachment; filename="inner.eml"

            Subject: Inner

            Inner text
            --b--
            """.trimIndent(),
        )

        val parts = (message.body as Multipart).bodyParts
        assertThat(parts.map { it.mimeType })
            .containsExactly("text/plain", "application/octet-stream", "message/rfc822")
        assertThat(parts[1].body.readBytes()).isEqualTo(byteArrayOf(0, 1, 2))
        // An attached message isn't parsed, so that it can be opened as a file.
        assertThat(parts[2].body).isInstanceOf<SizeAware>()
    }

    @Test
    fun `content before the first header should be ignored`() {
        val beginnings = listOf("\uFEFF", "\r\n\r\n", "From alice@example.com Thu Dec 24 10:00:00 2026\r\n")

        val messages = beginnings.map { parse("${it}Subject: Test\r\nFrom: alice@example.com\r\n\r\nText") }

        assertThat(messages.map { it.subject }).containsExactly("Test", "Test", "Test")
    }

    @Test
    fun `other files should not be opened`() {
        val files = listOf(
            "",
            "Hello",
            "%PDF-1.4\n%....\n",
            "BEGIN:VCARD\nVERSION:3.0\nFN:Alice\nEND:VCARD\n",
            "<html><body>From: Alice</body></html>",
        )

        files.forEach { content ->
            assertThat(runCatching { parse(content) }, content).isFailure().isInstanceOf<NotAMessageException>()
        }
    }

    @Test
    fun `other files with the signature of Outlook should be reported`() {
        val file = temporaryFolder.newFile()
        file.writeBytes(
            intArrayOf(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1).map { it.toByte() }.toByteArray() +
                ByteArray(2000),
        )

        assertThat(runCatching { parse(file) }).isFailure()
    }

    @Test
    fun `too many nested parts should be reported`() {
        for (depth in listOf(60, 20_000)) {
            val content = buildString {
                append("Subject: Test\r\n")
                repeat(depth) { append("Content-Type: multipart/mixed; boundary=\"b$it\"\r\n\r\n--b$it\r\n") }
            }

            assertThat(runCatching { parse(content) }).isFailure().isInstanceOf<MessagingException>()
        }
    }

    @Test
    fun `too many parts should be reported`() {
        val content = "Subject: Test\r\nContent-Type: multipart/mixed; boundary=\"b\"\r\n\r\n" +
            "--b\r\n\r\n\r\n".repeat(6_000)

        assertThat(runCatching { parse(content) }).isFailure().isInstanceOf<MessagingException>()
    }

    private fun Body.readBytes(): ByteArray = MimeUtility.decodeBody(this, TestLogger())!!.use { it.readBytes() }

    private fun Body.readText(): String = readBytes().decodeToString()

    private fun parse(content: String): MimeMessage {
        return parse(temporaryFolder.newFile().apply { writeText(content.replace(LINE_BREAK, "\r\n")) })
    }

    private fun parse(file: File) = testSubject.parse(file, temporaryFolder.newFolder())
}
