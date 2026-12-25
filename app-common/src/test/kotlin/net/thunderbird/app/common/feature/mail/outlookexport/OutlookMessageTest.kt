package net.thunderbird.app.common.feature.mail.outlookexport

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.internet.MessageExtractor
import com.fsck.k9.mail.internet.MimeMessage
import java.util.Date
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.library.outlook.pst.PstAddress
import net.thunderbird.library.outlook.pst.PstRecipient
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class OutlookMessageTest : RobolectricTest() {
    private val logger = TestLogger()

    init {
        BinaryTempFileBody.setTempDirectory(RuntimeEnvironment.getApplication().cacheDir)
    }

    @Test
    fun `header and flags`() {
        // Arrange
        val message = parse(
            """
            From: =?UTF-8?Q?J=C3=B6rg?= <joerg@example.com>
            Sender: Office <office@example.com>
            To: Alice <alice@example.com>, bob@example.com
            Cc: Carol <carol@example.com>
            Bcc: dave@example.com
            Subject: =?UTF-8?Q?Gr=C3=BC=C3=9Fe?=
            Date: Thu, 24 Dec 2026 10:00:00 +0000
            Message-ID: <1@example.com>
            In-Reply-To: <2@example.com>
            References: <3@example.com>
             <2@example.com>
            Importance: high
            X-K9mail-Identity: !l=1&o=2
             &secret=3
            X-Other: 1

            Text
            """,
        )
        message.internalDate = Date(1_800_000_000_000)
        message.setFlags(setOf(Flag.SEEN, Flag.FLAGGED, Flag.ANSWERED, Flag.FORWARDED), true)

        // Act
        val testSubject = createTestSubject(message)

        // Assert
        assertThat(testSubject.messageClass).isEqualTo("IPM.Note")
        assertThat(testSubject.subject).isEqualTo("Grüße")
        assertThat(testSubject.from).isEqualTo(PstAddress("Jörg", "joerg@example.com"))
        assertThat(testSubject.sender).isEqualTo(PstAddress("Office", "office@example.com"))
        assertThat(testSubject.readRecipients()).containsExactly(
            PstRecipient(PstRecipient.Type.TO, PstAddress("Alice", "alice@example.com")),
            PstRecipient(PstRecipient.Type.TO, PstAddress(null, "bob@example.com")),
            PstRecipient(PstRecipient.Type.CC, PstAddress("Carol", "carol@example.com")),
            PstRecipient(PstRecipient.Type.BCC, PstAddress(null, "dave@example.com")),
        )
        assertThat(testSubject.messageId).isEqualTo("<1@example.com>")
        assertThat(testSubject.inReplyTo).isEqualTo("<2@example.com>")
        assertThat(testSubject.references).isEqualTo("<3@example.com> <2@example.com>")
        assertThat(testSubject.sentTime).isEqualTo(1_798_106_400_000)
        assertThat(testSubject.receivedTime).isEqualTo(1_800_000_000_000)
        assertThat(testSubject.importance).isEqualTo(2)
        assertThat(testSubject.isRead).isTrue()
        assertThat(testSubject.isFlagged).isTrue()
        assertThat(testSubject.isAnswered).isTrue()
        assertThat(testSubject.isForwarded).isTrue()
        assertThat(testSubject.isDraft).isFalse()
        val headers = testSubject.transportHeaders.lines()
        assertThat(headers.first()).isEqualTo("From: =?UTF-8?Q?J=C3=B6rg?= <joerg@example.com>")
        assertThat(headers.last()).isEqualTo("X-Other: 1")
        assertThat(headers.filter { "secret" in it || "Identity" in it }).isEmpty()
    }

    @Test
    fun `message with text only`() {
        val testSubject = createTestSubject(parse("Content-Type: text/plain; charset=utf-8\n\nÄpfel"))

        assertThat(testSubject.readBody().text).isEqualTo("Äpfel")
        assertThat(testSubject.readBody().html).isNull()
        assertThat(testSubject.readAttachments()).isEmpty()
    }

    @Test
    fun `message with alternatives, picture and attachment`() {
        // Arrange
        val message = parse(
            """
            Content-Type: multipart/mixed; boundary="a"

            --a
            Content-Type: multipart/related; boundary="b"

            --b
            Content-Type: multipart/alternative; boundary="c"

            --c
            Content-Type: text/plain

            Plain
            --c
            Content-Type: text/html; charset=iso-8859-1
            Content-Transfer-Encoding: quoted-printable

            <head><meta http-equiv=3D"Content-Type" content=3D"text/html; charset=3Diso-8859-1"></head>=C4pfel <img src=3D"cid:1@x">
            --c--
            --b
            Content-Type: image/png
            Content-ID: <1@x>
            Content-Transfer-Encoding: base64

            AAEC
            --b--
            --a
            Content-Type: application/pdf; name="Report.pdf"
            Content-Disposition: attachment; filename="Report.pdf"

            PDF
            --a
            Content-Type: text/plain
            Content-Disposition: attachment; filename="notes.txt"

            Notes
            --a--
            """,
        )

        // Act
        val testSubject = createTestSubject(message)

        // Assert
        assertThat(testSubject.readBody().text).isEqualTo("Plain")
        assertThat(testSubject.readBody().html).isEqualTo(
            "<head><meta http-equiv=\"Content-Type\" content=\"text/html; charset=utf-8\"></head>" +
                "Äpfel <img src=\"cid:1@x\">",
        )
        val (picture, pdf, notes) = testSubject.readAttachments()
        assertThat(picture.isInline).isTrue()
        assertThat(picture.contentId).isEqualTo("1@x")
        assertThat(picture.openData()?.readBytes()).isNotNull().isEqualTo(byteArrayOf(0, 1, 2))
        assertThat(pdf.name).isEqualTo("Report.pdf")
        assertThat(pdf.mimeType).isEqualTo("application/pdf")
        assertThat(pdf.isInline).isFalse()
        assertThat(notes.name).isEqualTo("notes.txt")
        assertThat(notes.openData()?.readBytes()?.decodeToString()).isEqualTo("Notes")
    }

    @Test
    fun `several texts should be combined`() {
        val message = parse(
            """
            Content-Type: multipart/mixed; boundary="a"

            --a
            Content-Type: text/html

            <b>One</b>
            --a
            Content-Type: text/plain

            Two <3
            --a--
            """,
        )

        val body = createTestSubject(message).readBody()

        assertThat(body.text).isNull()
        assertThat(body.html).isNotNull().transform { it.replace(Regex("<div[^>]*>|</div>"), "|") }
            .isEqualTo("<b>One</b>\n|Two &lt;3|")
    }

    @Test
    fun `attached messages`() {
        // Arrange
        val message = parse(
            """
            Content-Type: multipart/mixed; boundary="a"

            --a
            Content-Type: text/plain

            Outer
            --a
            Content-Type: message/rfc822

            Subject: Inner
            Content-Type: multipart/mixed; boundary="b"

            --b
            Content-Type: text/plain

            Inner text
            --b
            Content-Type: application/octet-stream; name="file.bin"

            Data
            --b--
            --a--
            """,
        )

        // Act
        val testSubject = createTestSubject(message)

        // Assert
        assertThat(testSubject.readBody().text).isEqualTo("Outer")
        val attachment = testSubject.readAttachments().single()
        assertThat(attachment.isMessage).isTrue()
        assertThat(attachment.name).isEqualTo("Inner")
        val innerMessage = attachment.readMessage()!!
        assertThat(innerMessage.readBody().text).isEqualTo("Inner text")
        assertThat(innerMessage.isRead).isTrue()
        assertThat(innerMessage.readAttachments().single().name).isEqualTo("file.bin")
    }

    @Test
    fun `attached message that was not parsed`() {
        val message = parse(
            """
            Content-Type: multipart/mixed; boundary="a"

            --a
            Content-Type: message/rfc822
            Content-Transfer-Encoding: base64

            U3ViamVjdDogSW5uZXINCg0KSW5uZXIgdGV4dA==
            --a--
            """,
        )

        val attachment = createTestSubject(message).readAttachments().single()

        assertThat(attachment.readMessage()?.subject).isEqualTo("Inner")
        assertThat(attachment.readMessage()?.readBody()?.text).isEqualTo("Inner text")
    }

    @Test
    fun `message with S-MIME signature should be kept unchanged`() {
        val content = "--a\r\nContent-Type: text/plain\r\n\r\nText\r\n--a\r\n" +
            "Content-Type: application/pkcs7-signature; name=\"smime.p7s\"\r\n\r\nSignature\r\n--a--\r\n"
        val contentType = "multipart/signed; protocol=\"application/pkcs7-signature\"; boundary=\"a\""

        val testSubject = createTestSubject(parse("Subject: Test\r\nContent-Type: $contentType\r\n\r\n$content"))

        assertThat(testSubject.messageClass).isEqualTo("IPM.Note.SMIME.MultipartSigned")
        assertThat(testSubject.readBody().text).isEqualTo("Text")
        val attachment = testSubject.readAttachments().single()
        assertThat(attachment.mimeType).isEqualTo("multipart/signed")
        assertThat(attachment.openData()!!.readBytes().decodeToString())
            .isEqualTo("MIME-Version: 1.0\r\nContent-Type: $contentType\r\n\r\n$content")
    }

    @Test
    fun `encrypted messages should stay encrypted`() {
        val smime = createTestSubject(
            parse(
                "Content-Type: application/pkcs7-mime; name=\"smime.p7m\"\nContent-Transfer-Encoding: base64\n\nAAEC",
            ),
        )
        val openPgp = createTestSubject(
            parse(
                """
                Content-Type: multipart/encrypted; protocol="application/pgp-encrypted"; boundary="a"

                --a
                Content-Type: application/pgp-encrypted

                Version: 1
                --a
                Content-Type: application/octet-stream; name="encrypted.asc"

                Secret
                --a--
                """,
            ),
        )

        assertThat(smime.messageClass).isEqualTo("IPM.Note.SMIME")
        assertThat(smime.readAttachments().single().name).isEqualTo("smime.p7m")
        assertThat(smime.readAttachments().single().openData()!!.readBytes()).isEqualTo(byteArrayOf(0, 1, 2))
        assertThat(openPgp.readAttachments().map { it.name }).containsExactly("attachment.pgp", "encrypted.asc")
        assertThat(openPgp.readBody().text).isNull()
    }

    @Test
    fun `message without content`() {
        val message = MimeMessage()

        val testSubject = createTestSubject(message)

        assertThat(testSubject.readBody().text).isNull()
        assertThat(testSubject.readAttachments()).isEmpty()
        assertThat(testSubject.from).isNull()
        assertThat(testSubject.readRecipients()).isEmpty()
    }

    private fun createTestSubject(message: MimeMessage): OutlookMessage {
        return OutlookMessage(message, OutlookContentReader(MessageExtractor(logger), logger), isDraft = false)
    }

    private fun parse(content: String): MimeMessage {
        val bytes = content.trimIndent().replace(Regex("\r?\n"), "\r\n").toByteArray()
        return MimeMessage.parseMimeMessage(bytes.inputStream(), true, logger)
    }
}
