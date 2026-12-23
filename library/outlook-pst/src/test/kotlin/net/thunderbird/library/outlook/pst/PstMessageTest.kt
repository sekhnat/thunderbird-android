package net.thunderbird.library.outlook.pst

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import org.junit.Test

class PstMessageTest {
    @Test
    fun `properties should be read`() {
        // Arrange
        val testSubject = createTestSubject(
            message(
                "\u0001\u0005Re: Subject",
                0x007D to string("Received: by example.com"),
                0x0039 to time(1_600_000_000_123),
                0x0E06 to time(1_600_000_001_000),
                0x0E07 to int(0x1),
                0x1035 to string("<1@example.com>"),
                0x1042 to string("<2@example.com>"),
                0x1039 to string("<3@example.com> <2@example.com>"),
                0x1081 to int(103),
                0x1090 to int(2),
                0x0017 to int(2),
                0x300B to binary(byteArrayOf(1, 2, 3)),
            ),
        )

        // Assert
        assertThat(testSubject.messageClass).isEqualTo("IPM.Note")
        assertThat(testSubject.subject).isEqualTo("Re: Subject")
        assertThat(testSubject.transportHeaders).isEqualTo("Received: by example.com")
        assertThat(testSubject.sentTime).isEqualTo(1_600_000_000_123)
        assertThat(testSubject.receivedTime).isEqualTo(1_600_000_001_000)
        assertThat(testSubject.messageId).isEqualTo("<1@example.com>")
        assertThat(testSubject.inReplyTo).isEqualTo("<2@example.com>")
        assertThat(testSubject.references).isEqualTo("<3@example.com> <2@example.com>")
        assertThat(testSubject.searchKey).isEqualTo(byteArrayOf(1, 2, 3))
        assertThat(testSubject.importance).isEqualTo(2)
        assertThat(testSubject.isRead).isTrue()
        assertThat(testSubject.isAnswered).isTrue()
        assertThat(testSubject.isFlagged).isTrue()
        assertThat(testSubject.isForwarded).isFalse()
        assertThat(testSubject.isDraft).isFalse()
    }

    @Test
    fun `missing properties should have default values`() {
        // Arrange
        val testSubject = createTestSubject(TestMessage())

        // Assert
        assertThat(testSubject.messageClass).isEqualTo("")
        assertThat(testSubject.subject).isNull()
        assertThat(testSubject.from).isNull()
        assertThat(testSubject.sentTime).isNull()
        assertThat(testSubject.isRead).isFalse()
        assertThat(testSubject.readBody()).isEqualTo(PstBody(text = null, html = null))
        assertThat(testSubject.readRecipients()).isEmpty()
        assertThat(testSubject.readAttachments()).isEmpty()
    }

    @Test
    fun `addresses should be read`() {
        // Arrange
        val testSubject = createTestSubject(
            TestMessage(
                properties = mapOf(
                    0x0042 to string("Alice"),
                    0x0064 to string("EX"),
                    0x0065 to string("/O=COMPANY/CN=ALICE"),
                    0x5D02 to string("alice@example.com"),
                    0x0C1A to string("Assistant"),
                    0x0C1E to string("SMTP"),
                    0x0C1F to string("assistant@example.com"),
                ),
                recipients = listOf(
                    recipient(type = 1, name = "Bob", addressType = "SMTP", address = "bob@example.com"),
                    recipient(type = 2, name = "Carol", addressType = "EX", address = "/O=COMPANY/CN=CAROL"),
                    recipient(type = 3, name = "Dan", addressType = "EX", address = "/O=COMPANY/CN=DAN") +
                        (0x39FE to string("dan@example.com")),
                ),
            ),
        )

        // Assert
        assertThat(testSubject.from).isEqualTo(PstAddress("Alice", "alice@example.com"))
        assertThat(testSubject.sender).isEqualTo(PstAddress("Assistant", "assistant@example.com"))
        assertThat(testSubject.readRecipients()).containsExactly(
            PstRecipient(PstRecipient.Type.TO, PstAddress("Bob", "bob@example.com")),
            PstRecipient(PstRecipient.Type.CC, PstAddress("Carol", null)),
            PstRecipient(PstRecipient.Type.BCC, PstAddress("Dan", "dan@example.com")),
        )
    }

    @Test
    fun `text should be decoded with the codepage of the message`() {
        // Arrange
        val testSubject = createTestSubject(
            TestMessage(
                mapOf(
                    0x3FFD to int(1251),
                    0x3FDE to int(65001),
                    0x0037 to string8("Привет", "windows-1251"),
                    0x1000 to string8("Текст", "windows-1251"),
                    0x1013 to binary("<p>Текст</p>".toByteArray()),
                ),
            ),
        )

        // Assert
        assertThat(testSubject.subject).isEqualTo("Привет")
        assertThat(testSubject.readBody()).isEqualTo(PstBody(text = "Текст", html = "<p>Текст</p>"))
    }

    @Test
    fun `text should be extracted from RTF if there is nothing else`() {
        val html = createTestSubject(TestMessage(mapOf(0x1009 to rtf("""{\rtf1\fromhtml1 {\*\htmltag64 <p>}Hi}"""))))
        val text = createTestSubject(TestMessage(mapOf(0x1009 to rtf("""{\rtf1 {\b Hi} there\par}"""))))

        assertThat(html.readBody()).isEqualTo(PstBody(text = null, html = "<p>Hi"))
        assertThat(text.readBody()).isEqualTo(PstBody(text = "Hi there\r\n", html = null))
    }

    @Test
    fun `attachments should be read`() {
        // Arrange
        val largeData = ByteArray(9_000_000) { (it / 1000).toByte() }
        val testSubject = createTestSubject(
            TestMessage(
                attachments = listOf(
                    TestAttachment(
                        mapOf(
                            0x3705 to int(1),
                            0x3704 to string("PICTUR~1.PNG"),
                            0x3707 to string("Picture 1.png"),
                            0x370E to string("image/png"),
                            0x3712 to string("image001"),
                            0x3714 to int(4),
                            0x3701 to binary(byteArrayOf(0x78, 0x9C.toByte(), 1, 2)),
                        ),
                    ),
                    TestAttachment(mapOf(0x3705 to int(1), 0x3704 to string("LARGE.BIN"), 0x3701 to binary(largeData))),
                    TestAttachment(
                        mapOf(
                            0x3705 to int(7),
                            0x3707 to string("Shared.docx"),
                            0x370D to string("https://example.com/x"),
                        ),
                    ),
                ),
            ),
        )

        // Act
        val (picture, large, link) = testSubject.readAttachments()

        // Assert
        assertThat(picture.name).isEqualTo("Picture 1.png")
        assertThat(picture.mimeType).isEqualTo("image/png")
        assertThat(picture.contentId).isEqualTo("image001")
        assertThat(picture.isInline).isTrue()
        assertThat(picture.linkedPath).isNull()
        assertThat(picture.openData()?.readBytes()).isNotNull().isEqualTo(byteArrayOf(0x78, 0x9C.toByte(), 1, 2))
        assertThat(large.name).isEqualTo("LARGE.BIN")
        assertThat(large.isInline).isFalse()
        assertThat(large.openData()?.readBytes().contentEquals(largeData)).isTrue()
        assertThat(link.openData()).isNull()
        assertThat(link.linkedPath).isEqualTo("https://example.com/x")
    }

    @Test
    fun `message with many attachments should be complete`() {
        // Arrange
        val names = List(700) { "File $it" }
        val testSubject = createTestSubject(
            TestMessage(attachments = names.map { TestAttachment(mapOf(0x3707 to string(it))) }),
        )

        // Assert
        assertThat(testSubject.readAttachments().map { it.name }).isEqualTo(names)
    }

    @Test
    fun `attached messages should be read`() {
        // Arrange
        val file = TestAttachment(mapOf(0x3707 to string("File"), 0x3701 to binary(byteArrayOf(1))))
        val innerMessage = TestMessage(message("Inner").properties, attachments = listOf(file))
        val testSubject = createTestSubject(
            TestMessage(attachments = listOf(TestAttachment(mapOf(0x3705 to int(5)), innerMessage))),
        )

        // Act
        val attachment = testSubject.readAttachments().single()
        val result = attachment.readMessage()

        // Assert
        assertThat(attachment.isMessage).isTrue()
        assertThat(result?.subject).isEqualTo("Inner")
        assertThat(result?.readAttachments()?.single()?.openData()?.readBytes()).isNotNull().isEqualTo(byteArrayOf(1))
    }

    private fun recipient(type: Int, name: String, addressType: String, address: String) = mapOf(
        0x0C15 to int(type),
        0x3001 to string(name),
        0x3002 to string(addressType),
        0x3003 to string(address),
    )

    /** The variant without compression. */
    private fun rtf(text: String) = binary(
        bytes {
            int(text.length + 12)
            int(text.length)
            int(0x414C454D)
            int(0)
            bytes(text.toByteArray())
        },
    )

    private fun createTestSubject(message: TestMessage): PstMessage {
        val file = TestPst().build(listOf(TestFolder("Inbox", listOf(message)))).open()
        return file.readMessage(file.readFolders().single().messageIds.single())
    }
}
