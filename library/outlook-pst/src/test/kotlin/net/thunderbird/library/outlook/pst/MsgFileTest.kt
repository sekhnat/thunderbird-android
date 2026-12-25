package net.thunderbird.library.outlook.pst

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFailure
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.io.OutputStream
import kotlin.random.Random
import org.junit.Test

class MsgFileTest {
    @Test
    fun `properties should be read`() {
        // Arrange
        val message = message(
            "Re: Grüße 😀",
            0x007D to string("Received: by example.com"),
            0x0039 to time(1_600_000_000_123),
            0x0E06 to time(1_600_000_001_000),
            0x0E07 to int(0x1),
            0x1000 to string("Text"),
            0x1013 to binary("<p>Ünï</p>".toByteArray()),
            0x3FDE to int(65001),
            0x1035 to string("<1@example.com>"),
            0x1090 to int(2),
            0x0017 to int(2),
            0x0042 to string("Alice"),
            0x0064 to string("SMTP"),
            0x0065 to string("alice@example.com"),
        )

        // Act
        val result = open(message)

        // Assert
        assertThat(result.messageClass).isEqualTo("IPM.Note")
        assertThat(result.subject).isEqualTo("Re: Grüße 😀")
        assertThat(result.transportHeaders).isEqualTo("Received: by example.com")
        assertThat(result.sentTime).isEqualTo(1_600_000_000_123)
        assertThat(result.receivedTime).isEqualTo(1_600_000_001_000)
        assertThat(result.readBody()).isEqualTo(PstBody("Text", "<p>Ünï</p>"))
        assertThat(result.messageId).isEqualTo("<1@example.com>")
        assertThat(result.importance).isEqualTo(2)
        assertThat(result.isRead).isTrue()
        assertThat(result.isFlagged).isTrue()
        assertThat(result.isDraft).isFalse()
        assertThat(result.from).isEqualTo(PstAddress("Alice", "alice@example.com"))
    }

    @Test
    fun `text without Unicode should use the codepage of the message`() {
        val message = TestMessage(
            mapOf(
                0x001A to string8("IPM.Note", "windows-1251"),
                0x0037 to string8("Привет", "windows-1251"),
                0x3FFD to int(1251),
            ),
        )

        val result = open(message)

        assertThat(result.messageClass).isEqualTo("IPM.Note")
        assertThat(result.subject).isEqualTo("Привет")
    }

    @Test
    fun `text without Unicode should use the codepage of the language if the one of the message is missing`() {
        // The codepage for the internet is different from the one that is used in the file.
        val message = TestMessage(
            mapOf(0x0037 to string8("日本語", "windows-31j"), 0x3FDE to int(50220), 0x3FF1 to int(1041)),
        )

        assertThat(open(message).subject).isEqualTo("日本語")
    }

    @Test
    fun `text without Unicode in a western language should use the codepage for the internet`() {
        val message = TestMessage(
            mapOf(0x0037 to string8("Žluťoučký", "windows-1250"), 0x3FDE to int(1250), 0x3FF1 to int(1033)),
        )

        assertThat(open(message).subject).isEqualTo("Žluťoučký")
    }

    @Test
    fun `recipients should be read in the original order`() {
        val recipients = List(20) { index ->
            mapOf(
                0x0C15 to int(index % 3 + 1),
                0x3001 to string("Name $index"),
                0x3002 to string("SMTP"),
                0x3003 to string("user$index@example.com"),
            )
        }

        val result = open(TestMessage(recipients = recipients)).readRecipients()

        assertThat(result.map { it.address.name }).isEqualTo(List(20) { "Name $it" })
        assertThat(result.take(3).map { it.type })
            .containsExactly(PstRecipient.Type.TO, PstRecipient.Type.CC, PstRecipient.Type.BCC)
    }

    @Test
    fun `attachments of all sizes should be read`() {
        // Small streams are stored in another way than those with at least 4096 bytes.
        val sizes = listOf(0, 1, 64, 65, 511, 512, 513, 4_095, 4_096, 4_097, 100_000)
        val message = TestMessage(
            attachments = sizes.map { size ->
                TestAttachment(
                    mapOf(0x3705 to int(1), 0x3707 to string("$size.bin"), 0x3701 to binary(createData(size))),
                )
            },
        )

        listOf(512, 4096).forEach { sectorSize ->
            val result = open(message, sectorSize).readAttachments()

            assertThat(result.map { it.name }).isEqualTo(sizes.map { "$it.bin" })
            result.zip(sizes).forEach { (attachment, size) ->
                assertThat(attachment.openData()!!.readBytes().contentEquals(createData(size))).isTrue()
            }
        }
    }

    @Test
    fun `large file should be read`() {
        // Files with more than 7 MB need additional sectors for finding the parts of the sector table.
        val size = 20_000_000
        val attachment = TestAttachment(mapOf(0x3705 to int(1), 0x3701 to binary(createData(size))))

        val result = open(TestMessage(attachments = listOf(attachment))).readAttachments().single()

        assertThat(result.openData()!!.readBytes().contentEquals(createData(size))).isTrue()
    }

    @Test
    fun `attached messages should be read`() {
        val innerMessage = message("Inner", 0x1000 to string("Text"), 0x0E07 to int(1))
        val middleMessage = TestMessage(
            properties = mapOf(0x0037 to string("Middle"), 0x0E07 to int(1)),
            attachments = listOf(TestAttachment(mapOf(0x3705 to int(5)), innerMessage)),
        )
        val message = TestMessage(attachments = listOf(TestAttachment(mapOf(0x3705 to int(5)), middleMessage)))

        val middleResult = open(message).readAttachments().single().readMessage()!!
        val innerResult = middleResult.readAttachments().single().readMessage()!!

        assertThat(middleResult.subject).isEqualTo("Middle")
        assertThat(middleResult.isRead).isTrue()
        assertThat(innerResult.subject).isEqualTo("Inner")
        assertThat(innerResult.readBody().text).isEqualTo("Text")
    }

    @Test
    fun `object of another program should have no data`() {
        val file = CompoundFileWriter().write(
            storage(
                "__attach_version1.0_#00000000" to storage(
                    "__substg1.0_3701000D" to storage("CONTENTS" to TestEntry.Stream(byteArrayOf(1))),
                ),
            ),
        )

        val attachment = MsgFile.open(file.toSource()).message.readAttachments().single()

        assertThat(attachment.isMessage).isFalse()
        assertThat(attachment.openData()).isNull()
    }

    @Test
    fun `other files should not be opened`() {
        val files = listOf(ByteArray(0), "Hello".toByteArray(), ByteArray(10_000) { it.toByte() })

        files.forEach { file ->
            assertThat(
                runCatching {
                    MsgFile.open(file.toSource())
                },
            ).isFailure().isInstanceOf<PstException.NotPstFile>()
        }
    }

    @Test
    fun `too many nested messages should be reported`() {
        var message = message("Inner")
        repeat(30) { message = TestMessage(attachments = listOf(TestAttachment(mapOf(0x3705 to int(5)), message))) }

        val result = runCatching {
            var current = open(message)
            while (true) current = current.readAttachments().single().readMessage()!!
        }

        assertThat(result).isFailure().isInstanceOf<PstException.Damaged>()
    }

    @Test
    fun `damaged files should not cause unexpected errors`() {
        // Arrange
        val message = TestMessage(
            properties = message("Subject", 0x1000 to string("Text ".repeat(2_000))).properties,
            recipients = listOf(mapOf(0x3001 to string("Name"))),
            attachments = listOf(
                TestAttachment(mapOf(0x3705 to int(1), 0x3701 to binary(createData(10_000)))),
                TestAttachment(mapOf(0x3705 to int(5)), message("Inner")),
            ),
        )
        val content = CompoundFileWriter().write(message.toStorage())
        val random = Random(1)
        var failureCount = 0

        repeat(20_000) { index ->
            val damagedContent = if (index % 10 == 0) content.copyOf(random.nextInt(content.size)) else content.copyOf()
            repeat(random.nextInt(1, 5)) {
                if (damagedContent.isNotEmpty()) {
                    val value = if (random.nextBoolean()) random.nextInt() else random.nextInt(-5, 200)
                    damagedContent[random.nextInt(damagedContent.size)] = value.toByte()
                }
            }

            // Act
            try {
                MsgFile.open(damagedContent.toSource()).message.readEverything()
            } catch (_: PstException) {
                failureCount++
            }
        }

        // Assert
        assertThat(failureCount).isGreaterThan(1_000)
    }

    private fun PstMessage.readEverything() {
        subject
        readBody()
        readRecipients()
        readAttachments().forEach { attachment ->
            attachment.name
            attachment.openData()?.use { it.copyTo(OutputStream.nullOutputStream()) }
            attachment.readMessage()?.readEverything()
        }
    }

    private fun open(message: TestMessage, sectorSize: Int = 512): PstMessage {
        return MsgFile.open(CompoundFileWriter(sectorSize).write(message.toStorage()).toSource()).message
    }
}
