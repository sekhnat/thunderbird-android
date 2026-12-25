package net.thunderbird.app.common.feature.mail.outlookexport

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.fsck.k9.mail.Body
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Multipart
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.internet.MessageExtractor
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeUtility
import java.io.RandomAccessFile
import java.util.Date
import net.thunderbird.app.common.feature.mail.outlookimport.OutlookMessageConverter
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.library.outlook.pst.FileChannelPstSource
import net.thunderbird.library.outlook.pst.FileChannelPstTarget
import net.thunderbird.library.outlook.pst.PstFile
import net.thunderbird.library.outlook.pst.PstFileWriter
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.robolectric.RuntimeEnvironment

/**
 * Exports messages, imports them again, and compares the result with the original.
 */
class OutlookRoundTripTest : RobolectricTest() {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val logger = TestLogger()
    private val messageExtractor = MessageExtractor(logger)

    init {
        BinaryTempFileBody.setTempDirectory(RuntimeEnvironment.getApplication().cacheDir)
    }

    @Test
    fun `message with everything`() {
        // Arrange
        val message = parse(
            """
            From: =?UTF-8?Q?J=C3=B6rg?= <joerg@example.com>
            To: Alice <alice@example.com>, bob@example.com
            Cc: Carol <carol@example.com>
            Subject: Re: =?UTF-8?Q?Gr=C3=BC=C3=9Fe_=F0=9F=98=80?=
            Date: Thu, 24 Dec 2026 10:00:00 +0000
            Message-ID: <1@example.com>
            In-Reply-To: <2@example.com>
            Importance: high
            X-Custom: value
            Content-Type: multipart/mixed; boundary="a"

            --a
            Content-Type: multipart/related; boundary="b"

            --b
            Content-Type: multipart/alternative; boundary="c"

            --c
            Content-Type: text/plain; charset=utf-8
            Content-Transfer-Encoding: 8bit

            Äpfel
            --c
            Content-Type: text/html; charset=utf-8
            Content-Transfer-Encoding: 8bit

            <p>Äpfel</p><img src="cid:1@x">
            --c--
            --b
            Content-Type: image/png; name="picture.png"
            Content-ID: <1@x>
            Content-Disposition: inline; filename="picture.png"
            Content-Transfer-Encoding: base64

            AAEC
            --b--
            --a
            Content-Type: application/pdf; name="Report.pdf"
            Content-Disposition: attachment; filename="Report.pdf"
            Content-Transfer-Encoding: base64

            UERG
            --a--
            """,
        )
        message.internalDate = Date(1_800_000_000_000)
        message.setFlags(setOf(Flag.SEEN, Flag.FLAGGED, Flag.ANSWERED), true)

        // Act
        val result = exportAndImport(message)

        // Assert
        listOf("From", "To", "Cc", "Subject", "Date", "Message-ID", "In-Reply-To", "Importance", "X-Custom").forEach {
            assertThat(result.getHeader(it).toList(), it).isEqualTo(message.getHeader(it).toList())
        }
        assertThat(result.internalDate).isEqualTo(message.internalDate)
        assertThat(result.flags).isEqualTo(setOf(Flag.SEEN, Flag.FLAGGED, Flag.ANSWERED))
        assertThat(result.describe()).isEqualTo(message.describe())
    }

    @Test
    fun `messages with S-MIME`() {
        val content = "--a\r\nContent-Type: text/plain\r\n\r\nText\r\n--a\r\n" +
            "Content-Type: application/pkcs7-signature; name=\"smime.p7s\"\r\n\r\nSignature\r\n--a--\r\n"
        val signedMessage = parse(
            "Subject: Signed\r\nContent-Type: multipart/signed; protocol=\"application/pkcs7-signature\"; " +
                "boundary=\"a\"\r\n\r\n$content",
        )
        val encryptedMessage = parse(
            "Content-Type: application/pkcs7-mime; name=\"smime.p7m\"\nContent-Transfer-Encoding: base64\n\nAAEC",
        )

        val signedResult = exportAndImport(signedMessage)
        val encryptedResult = exportAndImport(encryptedMessage)

        assertThat(signedResult.isMimeType("multipart/signed")).isTrue()
        assertThat((signedResult.body as Multipart).bodyParts.map { it.body.readText() })
            .containsExactly("Text", "Signature")
        assertThat(encryptedResult.describe().last()).isEqualTo("application/pkcs7-mime: " + "\u0000\u0001\u0002")
    }

    /** Lists the parts that contain something. */
    private fun Part.describe(): List<String> = when (val body = body) {
        is Multipart -> body.bodyParts.flatMap { it.describe() }
        is Message -> listOf("message") + body.describe()
        null -> emptyList()
        else -> listOf("$mimeType: ${body.readText()}")
    }.filter { it != "text/plain: " }

    private fun Body.readText(): String {
        return MimeUtility.decodeBody(this, logger)!!.use { it.readBytes() }.decodeToString()
    }

    private fun exportAndImport(message: Message): Message {
        val file = temporaryFolder.newFile()
        RandomAccessFile(file, "rw").use { output ->
            PstFileWriter(FileChannelPstTarget(output.channel), name = "Test").apply {
                val outlookMessage =
                    OutlookMessage(message, OutlookContentReader(messageExtractor, logger), isDraft = false)
                assertThat(addMessage(addFolder("Folder"), outlookMessage)).isTrue()
                finish()
            }
        }
        val pstFile = PstFile.open(FileChannelPstSource(RandomAccessFile(file, "r").channel))
        val messageId = pstFile.readFolders().last().messageIds.single()
        return OutlookMessageConverter(logger, getMimeTypeByExtension = { "application/octet-stream" })
            .convert(pstFile.readMessage(messageId)).message
    }

    private fun parse(content: String): MimeMessage {
        val bytes = content.trimIndent().replace(Regex("\r?\n"), "\r\n").toByteArray()
        return MimeMessage.parseMimeMessage(bytes.inputStream(), true, logger)
    }
}
