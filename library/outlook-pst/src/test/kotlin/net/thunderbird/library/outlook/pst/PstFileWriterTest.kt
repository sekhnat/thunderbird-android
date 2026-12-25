package net.thunderbird.library.outlook.pst

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFailure
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isInstanceOf
import assertk.assertions.isLessThan
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import java.io.IOException
import java.io.InputStream
import org.junit.Test

private const val REGION_SIZE = 253_952

class PstFileWriterTest {
    private val target = InMemoryPstTarget()

    @Test
    fun `empty file should be valid`() {
        // Arrange
        val testSubject = PstFileWriter(target, name = "Work", id = ByteArray(16) { it.toByte() })

        // Act
        testSubject.finish()

        // Assert
        PstValidator(target.toByteArray()).validate()
        val file = target.open()
        assertThat(file.id).isEqualTo(ByteArray(16) { it.toByte() })
        assertThat(file.readFolders().map { it.path to it.type })
            .containsExactly(listOf("Deleted Items") to PstFolder.Type.DELETED_ITEMS)
    }

    @Test
    fun `folders should be readable`() {
        // Act
        val file = write {
            val inbox = addFolder("Inbox")
            val project = addFolder("Project", inbox)
            addFolder("Ünï 日本 😀", project)
            addMessage(project, FakeMessage(subject = "One", isRead = true))
            addMessage(inbox, FakeMessage(subject = "Two"))
            addMessage(project, FakeMessage(subject = "Three"))
            addFolder("Archive")
        }

        // Assert
        val folders = file.readFolders()
        assertThat(folders.map { it.path }).containsExactly(
            listOf("Deleted Items"),
            listOf("Inbox"),
            listOf("Inbox", "Project"),
            listOf("Inbox", "Project", "Ünï 日本 😀"),
            listOf("Archive"),
        )
        assertThat(folders.all { it.containsMail }).isTrue()
        assertThat(folders.map { folder -> folder.messageIds.map { file.readMessage(it).subject } }).containsExactly(
            emptyList<String>(),
            listOf("Two"),
            listOf("One", "Three"),
            emptyList<String>(),
            emptyList<String>(),
        )
    }

    @Test
    fun `message should be readable`() {
        // Arrange
        val message = FakeMessage(
            messageClass = "IPM.Note.SMIME",
            searchKey = ByteArray(16) { 7 },
            subject = "Re: Grüße 😀",
            transportHeaders = "From: alice@example.com\r\nX-Test: 1\r\n",
            messageId = "<1@example.com>",
            inReplyTo = "<2@example.com>",
            references = "<3@example.com> <2@example.com>",
            sentTime = 1_600_000_000_123,
            receivedTime = 1_600_000_001_000,
            creationTime = 1_600_000_002_000,
            isRead = true,
            isDraft = true,
            isFlagged = true,
            isAnswered = true,
            importance = 2,
            from = PstAddress("Alice", "alice@example.com"),
            sender = PstAddress("Assistant", "assistant@example.com"),
            body = PstBody(text = "Text", html = "<p>Ünï 日本 😀</p>"),
            recipients = listOf(
                PstRecipient(PstRecipient.Type.TO, PstAddress("Bob", "bob@example.com")),
                PstRecipient(PstRecipient.Type.CC, PstAddress("carol@example.com", "carol@example.com")),
                PstRecipient(PstRecipient.Type.BCC, PstAddress("Dave", "dave@example.com")),
            ),
        )

        // Act
        val result = writeMessage(message)

        // Assert
        assertThat(result).hasSameContentAs(message)
    }

    @Test
    fun `message without anything should be readable`() {
        val message = FakeMessage()

        val result = writeMessage(message)

        assertThat(result.messageClass).isEqualTo("IPM.Note")
        assertThat(result.readRecipients()).isEmpty()
        assertThat(result.readAttachments()).isEmpty()
        assertThat(result.searchKey.size).isEqualTo(16)
    }

    @Test
    fun `forwarded message should be readable`() {
        val message = FakeMessage(isForwarded = true, importance = 0)

        val result = writeMessage(message)

        assertThat(result.isForwarded).isTrue()
        assertThat(result.isAnswered).isFalse()
        assertThat(result.importance).isEqualTo(0)
    }

    @Test
    fun `long texts should be readable`() {
        val message = FakeMessage(
            subject = "Subject ".repeat(1_000).trim(),
            transportHeaders = "Header: value\r\n".repeat(5_000),
            body = PstBody(text = "Text 日本 ".repeat(100_000), html = "<p>Ünï</p>".repeat(100_000)),
            recipients = List(500) { index ->
                PstRecipient(PstRecipient.Type.TO, PstAddress("Name $index", "user$index@example.com"))
            },
        )

        val result = writeMessage(message)

        assertThat(result).hasSameContentAs(message)
    }

    @Test
    fun `attachments of all sizes should be readable`() {
        // Around the limits for storing them in the heap, in one block, and in one level of a tree.
        val sizes = listOf(0, 1, 3_580, 3_581, 8_175, 8_176, 8_177, 16_352, 100_000, 8_176 * 1_021, 8_176 * 1_021 + 1)
        val message = FakeMessage(
            attachments = sizes.map { FakeAttachment(name = "$it.bin", data = createData(it)) },
        )

        val result = writeMessage(message)

        assertThat(result.readAttachments().map { it.name }).isEqualTo(sizes.map { "$it.bin" })
        result.readAttachments().forEachIndexed { index, attachment ->
            assertThat(attachment.openData()!!.readBytes().contentEquals(createData(sizes[index]))).isTrue()
        }
    }

    @Test
    fun `properties of attachments should be readable`() {
        val message = FakeMessage(
            attachments = listOf(
                FakeAttachment("Bild 😀.png", "image/png", contentId = "a@b", isInline = true, data = byteArrayOf(1)),
                FakeAttachment("no extension", mimeType = null, data = byteArrayOf(2)),
            ),
        )

        val (picture, file) = writeMessage(message).readAttachments()

        assertThat(picture.name).isEqualTo("Bild 😀.png")
        assertThat(picture.mimeType).isEqualTo("image/png")
        assertThat(picture.contentId).isEqualTo("a@b")
        assertThat(picture.isInline).isTrue()
        assertThat(file.name).isEqualTo("no extension")
        assertThat(file.mimeType).isEqualTo(null)
        assertThat(file.isInline).isFalse()
    }

    @Test
    fun `attached messages should be readable`() {
        val innerMessage = FakeMessage(
            subject = "Inner",
            body = PstBody("Text", null),
            attachments = listOf(FakeAttachment("file.bin", data = createData(20_000))),
        )
        val middleMessage = FakeMessage(
            subject = "Middle",
            attachments = listOf(FakeAttachment(name = null, message = innerMessage)),
        )
        val message = FakeMessage(attachments = listOf(FakeAttachment(name = null, message = middleMessage)))

        val attachment = writeMessage(message).readAttachments().single()

        assertThat(attachment.isMessage).isTrue()
        assertThat(attachment.name).isEqualTo("Middle")
        val middleResult = attachment.readMessage()!!
        assertThat(middleResult.subject).isEqualTo("Middle")
        val innerResult = middleResult.readAttachments().single().readMessage()!!
        assertThat(innerResult.subject).isEqualTo("Inner")
        assertThat(innerResult.readBody().text).isEqualTo("Text")
        assertThat(innerResult.readAttachments().single().openData()!!.readBytes().contentEquals(createData(20_000)))
            .isTrue()
    }

    @Test
    fun `attachment that can't be read should not prevent writing the message`() {
        // Arrange
        val attachments = listOf(
            FakeAttachment("broken.bin", inputStream = { BrokenInputStream(createData(10_000)) }),
            FakeAttachment("missing.bin", inputStream = { throw IOException() }),
            FakeAttachment("good.bin", data = byteArrayOf(1, 2, 3)),
        )
        var isComplete = true

        // Act
        val file = write {
            isComplete = addMessage(addFolder("Folder"), FakeMessage(subject = "Subject", attachments = attachments))
        }

        // Assert
        assertThat(isComplete).isFalse()
        val result = file.readMessage(file.readFolders().last().messageIds.single()).readAttachments()
        assertThat(result.map { it.openData()?.readBytes()?.size }).containsExactly(10_000, 0, 3)
    }

    @Test
    fun `message that can't be read should not change the file`() {
        // Act
        val file = write {
            val folder = addFolder("Folder")
            assertThat(addMessage(folder, FakeMessage(subject = "One"))).isTrue()
            val attachment = FakeAttachment(name = null, message = BrokenMessage())
            val size = size
            assertFailure { addMessage(folder, FakeMessage(attachments = listOf(attachment))) }
            assertThat(size).isEqualTo(this.size)
            addMessage(folder, FakeMessage(subject = "Two"))
        }

        // Assert
        assertThat(file.readFolders().last().messageIds.map { file.readMessage(it).subject })
            .containsExactly("One", "Two")
    }

    @Test
    fun `folder with many messages should be readable`() {
        // Act
        val count = 20_000
        val file = write {
            val folder = addFolder("Folder")
            repeat(count) { addMessage(folder, FakeMessage(subject = "Subject $it", isRead = it % 2 == 0)) }
        }

        // Assert
        val folder = file.readFolders().last()
        assertThat(folder.messageIds.size).isEqualTo(count)
        assertThat(file.readMessage(folder.messageIds.last()).subject).isEqualTo("Subject ${count - 1}")
        assertThat(folder.totalSize).isGreaterThan(0L)
    }

    @Test
    fun `folder with a very long list of messages should be readable`() {
        // The texts of the list need more blocks than one level of a tree can contain. These blocks aren't always full.
        val count = 10_000
        val subject = "Subject ".repeat(30)

        val file = write {
            val folder = addFolder("Folder")
            repeat(count) { addMessage(folder, FakeMessage(subject = "$subject$it")) }
        }

        val folder = file.readFolders().last()
        assertThat(folder.messageIds.size).isEqualTo(count)
        assertThat(file.readMessage(folder.messageIds.last()).subject).isEqualTo("$subject${count - 1}")
    }

    @Test
    fun `many folders and nested messages should be readable`() {
        val file = write {
            var parent = addFolder("Root")
            repeat(2_000) {
                val folder = addFolder("Folder $it", parent)
                addMessage(folder, FakeMessage(subject = "Subject $it"))
                if (it % 100 == 0) parent = folder
            }
        }

        assertThat(file.readFolders().sumOf { it.messageIds.size }).isEqualTo(2_000)
    }

    @Test
    fun `large file should contain all kinds of maps`() {
        // The first map of the free space is needed after 128 regions.
        val size = 140L * REGION_SIZE
        val attachment = FakeAttachment("large.bin", inputStream = { PatternInputStream(size) })

        val file = write { addMessage(addFolder("Folder"), FakeMessage(attachments = listOf(attachment))) }

        val message = file.readMessage(file.readFolders().last().messageIds.single())
        assertThat(message.readAttachments().single().openData()!!.isSameAs(PatternInputStream(size))).isTrue()
    }

    @Test
    fun `little memory should be used for large files`() {
        // Arrange
        var position = 0L
        val testSubject = PstFileWriter(target = { _, _, length -> position += length }, name = "Large")
        val folder = testSubject.addFolder("Folder")
        val attachment = FakeAttachment("large.bin", inputStream = { PatternInputStream(size = 50_000_000) })
        val message = FakeMessage(attachments = listOf(attachment))
        testSubject.addMessage(folder, message)
        val initialMemory = getUsedMemory()

        // Act
        repeat(40) { testSubject.addMessage(folder, message) }

        // Assert
        assertThat(getUsedMemory() - initialMemory).isLessThan(10_000_000L)
        testSubject.finish()
        assertThat(position).isGreaterThan(2_000_000_000L)
    }

    @Test
    fun `maps of large files should be at the expected positions`() {
        // Arrange
        val expectedTypes = mutableMapOf<Long, Int>()
        val pageTypes = mutableMapOf<Long, Int>()
        val testSubject = PstFileWriter(
            target = { position, buffer, length ->
                if (position > 0) {
                    assertThat(length).isEqualTo(REGION_SIZE)
                    val index = (position - 0x4400) / REGION_SIZE
                    var pagePosition = position
                    val types = listOfNotNull(
                        0x84,
                        0x83.takeIf { index % 8 == 0L },
                        0x82.takeIf { index >= 128 && (index - 128) % 496 == 0L },
                        0x85.takeIf { index >= 8192 && (index - 8192) % 31_744 == 0L },
                    )
                    types.forEach { type ->
                        expectedTypes[pagePosition] = type
                        pageTypes[pagePosition] = buffer[(pagePosition - position).toInt() + 496].toInt() and 0xFF
                        pagePosition += 512
                    }
                }
            },
            name = "Large",
        )
        val attachment = FakeAttachment("large.bin", inputStream = { PatternInputStream(size = 2_100_000_000) })

        // Act
        testSubject.addMessage(testSubject.addFolder("Folder"), FakeMessage(attachments = listOf(attachment)))
        testSubject.finish()

        // Assert
        assertThat(pageTypes).isEqualTo(expectedTypes)
        assertThat(pageTypes.values.count { it == 0x85 }).isEqualTo(1)
    }

    private fun write(block: PstFileWriter.() -> Unit): PstFile {
        PstFileWriter(target, name = "Test").apply(block).finish()
        PstValidator(target.toByteArray()).validate()
        return target.open()
    }

    private fun writeMessage(message: PstMessage): PstMessage {
        val file = write { assertThat(addMessage(addFolder("Folder"), message)).isTrue() }
        return file.readMessage(file.readFolders().last().messageIds.single())
    }

    private fun assertFailure(block: () -> Unit) {
        assertThat(runCatching(block)).isFailure().isInstanceOf<PstException>()
    }

    private fun assertk.Assert<PstMessage>.hasSameContentAs(expected: PstMessage) = given { actual ->
        assertThat(actual).prop(PstMessage::messageClass).isEqualTo(expected.messageClass.ifEmpty { "IPM.Note" })
        if (expected.searchKey.isNotEmpty()) assertThat(actual.searchKey).isEqualTo(expected.searchKey)
        val properties = listOf(
            PstMessage::subject,
            PstMessage::transportHeaders,
            PstMessage::messageId,
            PstMessage::inReplyTo,
            PstMessage::references,
            PstMessage::isRead,
            PstMessage::isDraft,
            PstMessage::isFlagged,
            PstMessage::isAnswered,
            PstMessage::importance,
            PstMessage::from,
            PstMessage::readRecipients,
            PstMessage::readBody,
        )
        properties.forEach { assertThat(it(actual), it.name).isEqualTo(it(expected)) }
        if (expected.sentTime != null) {
            assertThat(actual.sentTime).isNotNull().isEqualTo(expected.sentTime)
            assertThat(actual.receivedTime).isEqualTo(expected.receivedTime)
            assertThat(actual.creationTime).isEqualTo(expected.creationTime)
            assertThat(actual.sender).isEqualTo(expected.sender)
        }
    }

    @Suppress("ExplicitGarbageCollectionCall")
    private fun getUsedMemory(): Long {
        System.gc()
        return Runtime.getRuntime().run { totalMemory() - freeMemory() }
    }

    private class BrokenMessage : PstMessage by FakeMessage() {
        override fun readBody(): PstBody = throw PstException.Damaged("Broken")
    }

    private class BrokenInputStream(data: ByteArray) : InputStream() {
        private val inputStream = data.inputStream()

        override fun read(): Int = inputStream.read().also { if (it < 0) throw IOException() }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return inputStream.read(buffer, offset, length).also { if (it < 0) throw IOException() }
        }
    }
}
