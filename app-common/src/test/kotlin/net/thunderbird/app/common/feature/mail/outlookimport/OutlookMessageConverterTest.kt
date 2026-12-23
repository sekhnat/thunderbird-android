package net.thunderbird.app.common.feature.mail.outlookimport

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.BodyPart
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeUtility
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Date
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.library.outlook.pst.PstAddress
import net.thunderbird.library.outlook.pst.PstAttachment
import net.thunderbird.library.outlook.pst.PstBody
import net.thunderbird.library.outlook.pst.PstException
import net.thunderbird.library.outlook.pst.PstMessage
import net.thunderbird.library.outlook.pst.PstRecipient
import org.junit.After
import org.junit.Before
import org.junit.Test

class OutlookMessageConverterTest {
    private val logger = TestLogger()
    private val testSubject = OutlookMessageConverter(
        logger = logger,
        getMimeTypeByExtension = { if (it.endsWith(".pdf")) "application/pdf" else "application/octet-stream" },
    )
    private lateinit var tempDirectory: File

    @Before
    fun setUp() {
        tempDirectory = createTempDirectory().toFile()
        BinaryTempFileBody.setTempDirectory(tempDirectory)
    }

    @After
    fun tearDown() {
        tempDirectory.deleteRecursively()
    }

    @Test
    fun `sent message without header should be converted`() {
        // Arrange
        val pstMessage = FakePstMessage(
            subject = "Grüße\r\nBcc: injected@example.com",
            messageId = "<1@example.com>",
            inReplyTo = "<2@example.com>",
            references = "<3@example.com>\r\n <2@example.com>",
            sentTime = 1_600_000_000_000,
            isRead = true,
            isFlagged = true,
            isAnswered = true,
            importance = 2,
            from = PstAddress("Älice", "alice@example.com"),
            body = PstBody(text = "Text", html = null),
            recipients = listOf(
                PstRecipient(PstRecipient.Type.TO, PstAddress("Bob, Builder", "bob@example.com")),
                PstRecipient(PstRecipient.Type.TO, PstAddress("Carol", null)),
                PstRecipient(PstRecipient.Type.CC, PstAddress(null, "dan@example.com")),
                PstRecipient(PstRecipient.Type.BCC, PstAddress("Eve", "eve@example.com")),
            ),
        )

        // Act
        val message = testSubject.convert(pstMessage).message.sendAndReceive()

        // Assert
        assertThat(message.subject).isEqualTo("Grüße Bcc: injected@example.com")
        assertThat(message.from.toList()).containsExactly(Address("alice@example.com", "Älice"))
        assertThat(message.getRecipients(RecipientType.TO).toList()).containsExactly(
            Address("bob@example.com", "Bob, Builder"),
            Address("unknown@outlook.invalid", "Carol"),
        )
        assertThat(message.getRecipients(RecipientType.CC).toList()).containsExactly(Address("dan@example.com"))
        assertThat(message.getRecipients(RecipientType.BCC).toList())
            .containsExactly(Address("eve@example.com", "Eve"))
        assertThat(message.messageId).isEqualTo("<1@example.com>")
        assertThat(message.getHeader("In-Reply-To").toList()).containsExactly("<2@example.com>")
        assertThat(message.references.toList()).containsExactly("<3@example.com> <2@example.com>")
        assertThat(message.getHeader("Importance").toList()).containsExactly("high")
        assertThat(message.sentDate).isEqualTo(Date(1_600_000_000_000))
        assertThat(message.mimeType).isEqualTo("text/plain")
        assertThat(message.getText()).isEqualTo("Text")
    }

    @Test
    fun `flags and dates should be converted`() {
        // Arrange
        val pstMessage = FakePstMessage(receivedTime = 1_600_000_005_000, isRead = false, isForwarded = true)

        // Act
        val message = testSubject.convert(pstMessage).message

        // Assert
        assertThat(message.isSet(Flag.SEEN)).isFalse()
        assertThat(message.isSet(Flag.FLAGGED)).isFalse()
        assertThat(message.isSet(Flag.ANSWERED)).isFalse()
        assertThat(message.isSet(Flag.FORWARDED)).isTrue()
        assertThat(message.sentDate).isEqualTo(Date(1_600_000_005_000))
        assertThat(message.internalDate).isEqualTo(Date(1_600_000_005_000))
    }

    @Test
    fun `header of received message should be kept except for the structure`() {
        // Arrange
        val pstMessage = FakePstMessage(
            transportHeaders = """
                Received: from a by b; Mon, 01 Jan 2024 10:00:00 +0000
                Received: from c by a; Mon, 01 Jan 2024 09:59:00 +0000
                From: "Alice" <alice@example.com>
                To: bob@example.com
                Subject: =?utf-8?Q?Gr=C3=BC=C3=9Fe?=
                Date: Mon, 01 Jan 2024 09:58:00 +0000
                Message-ID: <header@example.com>
                List-Unsubscribe: <https://example.com/>
                MIME-Version: 1.0
                Content-Type: multipart/mixed; boundary="old"
                Content-Transfer-Encoding: base64
            """.trimIndent().replace("\n", "\r\n"),
            subject = "Other",
            messageId = "<property@example.com>",
            from = PstAddress("Other", "other@example.com"),
            body = PstBody(text = "Text", html = "<b>Text</b>"),
            recipients = listOf(PstRecipient(PstRecipient.Type.TO, PstAddress("Bob", "other@example.com"))),
        )

        // Act
        val message = testSubject.convert(pstMessage).message.sendAndReceive()

        // Assert
        assertThat(message.getHeader("Received").size).isEqualTo(2)
        assertThat(message.from.toList()).containsExactly(Address("alice@example.com", "Alice"))
        assertThat(message.getRecipients(RecipientType.TO).toList()).containsExactly(Address("bob@example.com"))
        assertThat(message.subject).isEqualTo("Grüße")
        assertThat(message.messageId).isEqualTo("<header@example.com>")
        assertThat(message.sentDate).isEqualTo(Date(1_704_103_080_000))
        assertThat(message.getHeader("List-Unsubscribe").toList()).containsExactly("<https://example.com/>")
        assertThat(message.getHeader("Content-Type").size).isEqualTo(1)
        assertThat(message.getHeader("MIME-Version").size).isEqualTo(1)
        assertThat(message.mimeType).isEqualTo("multipart/alternative")
        assertThat(message.parts.map { it.mimeType }).containsExactly("text/plain", "text/html")
        assertThat(message.parts[1].getText()).isEqualTo("<b>Text</b>")
    }

    @Test
    fun `attachments should be converted`() {
        // Arrange
        val image = Random(1).nextBytes(100)
        val file = Random(2).nextBytes(200_000)
        val pstMessage = FakePstMessage(
            body = PstBody(text = null, html = """<img src="cid:image001.png@01D0">"""),
            attachments = listOf(
                FakePstAttachment("image001.png", "image/png", contentId = "image001.png@01D0", data = image),
                FakePstAttachment("Übersicht \"1\".pdf", contentId = "unused", data = file),
                FakePstAttachment("odd", mimeType = "multipart/signed", data = byteArrayOf(1)),
                FakePstAttachment("Shared.docx", linkedPath = "https://example.com/x"),
                FakePstAttachment(name = null, data = null),
            ),
        )

        // Act
        val message = testSubject.convert(pstMessage).message.sendAndReceive()

        // Assert
        assertThat(message.mimeType).isEqualTo("multipart/mixed")
        val (related, pdf, odd) = message.parts
        val (link, empty) = message.parts.drop(3)
        assertThat(related.mimeType).isEqualTo("multipart/related")
        val (html, inlineImage) = related.parts
        assertThat(html.mimeType).isEqualTo("text/html")
        assertThat(inlineImage.mimeType).isEqualTo("image/png")
        assertThat(inlineImage.contentId).isEqualTo("image001.png@01D0")
        assertThat(inlineImage.disposition.startsWith("inline")).isTrue()
        assertThat(inlineImage.getData()).isEqualTo(image)
        assertThat(pdf.mimeType).isEqualTo("application/pdf")
        assertThat(pdf.disposition.startsWith("attachment")).isTrue()
        assertThat(pdf.contentId).isNull()
        assertThat(pdf.getData()).isEqualTo(file)
        assertThat(odd.mimeType).isEqualTo("application/octet-stream")
        assertThat(link.getText()).isEqualTo("https://example.com/x")
        assertThat(empty.getData()).isEqualTo(ByteArray(0))
    }

    @Test
    fun `attached message should be converted`() {
        // Arrange
        val attachedMessage = FakePstMessage(
            subject = "Inner",
            body = PstBody(text = "Inner text", html = null),
            attachments = listOf(FakePstAttachment("a.txt", "text/plain", data = "content".toByteArray())),
        )
        val pstMessage = FakePstMessage(
            body = PstBody(text = "Outer text", html = null),
            attachments = listOf(FakePstAttachment("Inner", message = attachedMessage)),
        )

        // Act
        val message = testSubject.convert(pstMessage).message.sendAndReceive()

        // Assert
        val part = message.parts[1]
        assertThat(part.mimeType).isEqualTo("message/rfc822")
        assertThat(part.disposition).isNull()
        val innerMessage = part.body as Message
        assertThat(innerMessage.subject).isEqualTo("Inner")
        assertThat(innerMessage.parts[0].getText()).isEqualTo("Inner text")
        assertThat(innerMessage.parts[1].getData().decodeToString()).isEqualTo("content")
    }

    @Test
    fun `signed content should be restored`() {
        val content = "--sig\r\nContent-Type: text/plain\r\n\r\nSigned text\r\n" +
            "--sig\r\nContent-Type: application/pkcs7-signature\r\n\r\nABC\r\n--sig--\r\n"
        val header = "Content-Type: multipart/signed; protocol=\"application/pkcs7-signature\"; boundary=sig\r\n\r\n"

        for (data in listOf(content, header + content)) {
            // Arrange
            val pstMessage = FakePstMessage(
                messageClass = "IPM.Note.SMIME.MultipartSigned",
                subject = "Signed",
                attachments = listOf(FakePstAttachment("smime.p7m", "multipart/signed", data = data.toByteArray())),
            )

            // Act
            val message = testSubject.convert(pstMessage).message.sendAndReceive()

            // Assert
            assertThat(message.subject).isEqualTo("Signed")
            assertThat(message.mimeType).isEqualTo("multipart/signed")
            assertThat(message.parts[0].getText()).isEqualTo("Signed text")
        }
    }

    @Test
    fun `invalid signed content should be kept as attachment`() {
        // Arrange
        val pstMessage = FakePstMessage(
            messageClass = "IPM.Note.SMIME.MultipartSigned",
            attachments = listOf(FakePstAttachment("smime.p7m", data = "something".toByteArray())),
        )

        // Act
        val message = testSubject.convert(pstMessage).message.sendAndReceive()

        // Assert
        assertThat(message.mimeType).isEqualTo("multipart/mixed")
        assertThat(message.parts[1].getData().decodeToString()).isEqualTo("something")
    }

    @Test
    fun `empty message should be converted`() {
        val message = testSubject.convert(FakePstMessage()).message.sendAndReceive()

        assertThat(message.mimeType).isEqualTo("text/plain")
        assertThat(message.from.toList()).isEmpty()
        assertThat(message.sentDate).isEqualTo(Date(0))
    }

    @Test
    fun `temporary files should be deleted`() {
        // Arrange
        val attachment = FakePstAttachment("a.bin", data = ByteArray(50_000))
        val attachedMessage = FakePstMessage(attachments = listOf(attachment))
        val pstMessage = FakePstMessage(
            transportHeaders = "Subject: A\r\n",
            attachments = listOf(attachment, FakePstAttachment("b", message = attachedMessage)),
        )
        val damagedMessage = FakePstMessage(
            attachments = listOf(attachment, FakePstAttachment("c", exception = PstException.Damaged("Test"))),
        )

        // Act
        testSubject.convert(pstMessage).close()
        val result = runCatching { testSubject.convert(damagedMessage) }

        // Assert
        assertThat(result.exceptionOrNull()!!).isInstanceOf<PstException.Damaged>()
        assertThat(tempDirectory.list()!!.toList()).isEmpty()
    }

    @Test
    fun `names should not contain line breaks`() {
        // Arrange
        val pstMessage = FakePstMessage(
            from = PstAddress("A\r\nX-Injected: 1", "a@example.com\r\nX-Injected: 2"),
            attachments = listOf(FakePstAttachment("a\r\nX-Injected: 3", data = ByteArray(1))),
        )

        // Act
        val output = ByteArrayOutputStream().also { testSubject.convert(pstMessage).message.writeTo(it) }.toString()

        // Assert
        assertThat(output).doesNotContain("\nX-Injected")
    }

    /** Makes sure that nothing gets lost by only comparing objects in memory. */
    private fun Message.sendAndReceive(): MimeMessage {
        val output = ByteArrayOutputStream().also { writeTo(it) }
        return MimeMessage.parseMimeMessage(output.toByteArray().inputStream(), false, logger)
    }

    private val Part.parts: List<BodyPart> get() = (body as Multipart).bodyParts

    private fun Part.getText(): String = getData().decodeToString().trimEnd()

    private fun Part.getData(): ByteArray {
        val output = ByteArrayOutputStream()
        MimeUtility.decodeBody(body, logger).use { it.copyTo(output) }
        return output.toByteArray()
    }
}

private class FakePstMessage(
    override val messageClass: String = "IPM.Note",
    override val subject: String? = null,
    override val transportHeaders: String? = null,
    override val messageId: String? = null,
    override val inReplyTo: String? = null,
    override val references: String? = null,
    override val sentTime: Long? = null,
    override val receivedTime: Long? = null,
    override val creationTime: Long? = null,
    override val isRead: Boolean = false,
    override val isDraft: Boolean = false,
    override val isFlagged: Boolean = false,
    override val isAnswered: Boolean = false,
    override val isForwarded: Boolean = false,
    override val importance: Int = 1,
    override val from: PstAddress? = null,
    override val sender: PstAddress? = null,
    override val searchKey: ByteArray = ByteArray(0),
    private val body: PstBody = PstBody(text = null, html = null),
    private val recipients: List<PstRecipient> = emptyList(),
    private val attachments: List<PstAttachment> = emptyList(),
) : PstMessage {
    override fun readBody(): PstBody = body
    override fun readRecipients(): List<PstRecipient> = recipients
    override fun readAttachments(): List<PstAttachment> = attachments
}

private class FakePstAttachment(
    override val name: String?,
    override val mimeType: String? = null,
    override val contentId: String? = null,
    override val linkedPath: String? = null,
    private val data: ByteArray? = null,
    private val message: PstMessage? = null,
    private val exception: Exception? = null,
) : PstAttachment {
    override val isInline: Boolean = false
    override val isMessage: Boolean = message != null

    override fun openData(): InputStream? {
        if (exception != null) throw exception
        return data?.inputStream()
    }

    override fun readMessage(): PstMessage? = message
}
