package net.thunderbird.library.outlook.pst

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import java.io.OutputStream
import java.util.TreeMap
import kotlin.random.Random
import net.thunderbird.library.outlook.pst.internal.BlockEncoding
import net.thunderbird.library.outlook.pst.internal.PstFormat
import org.junit.Test

private const val FOUR_GIGABYTES = 4L * 1024 * 1024 * 1024

class PstFileTest {
    @Test
    fun `all variants of the format should be readable`() {
        for (format in PstFormat.entries) {
            for (encoding in BlockEncoding.entries) {
                // Arrange
                val attachmentData = Random(1).nextBytes(100_000)
                val source = TestPst(PstWriter(format, encoding)).build(
                    listOf(
                        TestFolder(
                            name = "Inbox",
                            messages = listOf(
                                TestMessage(
                                    properties =
                                    message("Hello").properties + (0x1000 to string("Text\r\n".repeat(2000))),
                                    attachments = listOf(TestAttachment(mapOf(0x3701 to binary(attachmentData)))),
                                ),
                            ),
                        ),
                    ),
                )

                // Act
                val testSubject = source.open()
                val message = testSubject.readMessage(testSubject.readFolders().single().messageIds.single())

                // Assert
                assertThat(message.subject).isEqualTo("Hello")
                assertThat(message.readBody().text).isEqualTo("Text\r\n".repeat(2000))
                assertThat(
                    message.readAttachments().single().openData()?.readBytes(),
                ).isNotNull().isEqualTo(attachmentData)
            }
        }
    }

    @Test
    fun `data beyond 4 gigabytes should be readable`() {
        // Arrange
        val source = TestPst(PstWriter(firstPosition = 5 * FOUR_GIGABYTES))
            .build(listOf(TestFolder("Inbox", listOf(message("Far away")))))

        // Act
        val testSubject = source.open()

        // Assert
        assertThat(testSubject.readSubjects()).containsExactly("Far away")
    }

    @Test
    fun `large folders should be complete`() {
        // Arrange
        val subjects = List(5000) { "Message $it" }
        for (format in PstFormat.entries) {
            val source = TestPst(PstWriter(format)).build(listOf(TestFolder("Inbox", subjects.map { message(it) })))

            // Act
            val testSubject = source.open()
            val folder = testSubject.readFolders().single()

            // Assert
            assertThat(folder.messageIds.map { testSubject.readMessage(it).subject }).isEqualTo(subjects)
            assertThat(folder.totalSize).isEqualTo(5_000_000)
        }
    }

    @Test
    fun `folder tree should be read`() {
        // Arrange
        val source = TestPst().build(
            listOf(
                TestFolder(
                    name = "Inbox",
                    folders = listOf(TestFolder("Work", folders = listOf(TestFolder("2020"))), TestFolder("Empty")),
                ),
                TestFolder("Contacts", containerClass = "IPF.Contact"),
                TestFolder("Unknown", containerClass = null),
                TestFolder("Papierkorb", type = PstFolder.Type.DELETED_ITEMS),
                TestFolder("Unerwünscht", type = PstFolder.Type.JUNK),
            ),
        )

        // Act
        val folders = source.open().readFolders()

        // Assert
        assertThat(folders.map { Triple(it.path, it.type, it.containsMail) }).containsExactly(
            Triple(listOf("Inbox"), PstFolder.Type.REGULAR, true),
            Triple(listOf("Inbox", "Work"), PstFolder.Type.REGULAR, true),
            Triple(listOf("Inbox", "Work", "2020"), PstFolder.Type.REGULAR, true),
            Triple(listOf("Inbox", "Empty"), PstFolder.Type.REGULAR, true),
            Triple(listOf("Contacts"), PstFolder.Type.REGULAR, false),
            Triple(listOf("Unknown"), PstFolder.Type.REGULAR, true),
            Triple(listOf("Papierkorb"), PstFolder.Type.DELETED_ITEMS, true),
            Triple(listOf("Unerwünscht"), PstFolder.Type.JUNK, true),
        )
    }

    @Test
    fun `messages should be found if the table of the folder is missing`() {
        // Arrange
        val source = TestPst().build(listOf(TestFolder("Inbox", listOf(message("Lost")), hasContentsTable = false)))

        // Act
        val subjects = source.open().readSubjects()

        // Assert
        assertThat(subjects).containsExactly("Lost")
    }

    @Test
    fun `file ID should be read`() {
        assertThat(TestPst().build(emptyList()).open().id).isEqualTo(ByteArray(16) { it.toByte() })
    }

    @Test
    fun `closing should close the source`() {
        // Arrange
        val source = TestPst().build(emptyList())

        // Act
        source.open().close()

        // Assert
        assertThat(source.isClosed).isTrue()
    }

    @Test
    fun `other files should be rejected`() {
        val contents = listOf(ByteArray(0), ByteArray(10_000), "!BDN".toByteArray() + ByteArray(10_000))
        for (content in contents) {
            assertFailure { PstFile.open(sourceOf(content)) }.isInstanceOf<PstException.NotPstFile>()
        }
    }

    @Test
    fun `unsupported versions and encodings should be rejected`() {
        val content = TestPst().build(emptyList()).toByteArray()
        val newVersion = content.copyOf().also { it[10] = 36 }
        val encrypted = content.copyOf().also { it[513] = 0x10 }

        assertFailure { PstFile.open(sourceOf(newVersion)) }.isInstanceOf<PstException.Unsupported>()
        assertFailure { PstFile.open(sourceOf(encrypted)) }.isInstanceOf<PstException.Unsupported>()
    }

    @Test
    fun `damaged files should only cause expected exceptions`() {
        // Arrange
        val attachment = TestAttachment(mapOf(0x3705 to int(5)), message("Attached"))
        val content = TestPst().build(
            listOf(
                TestFolder(
                    name = "Inbox",
                    messages = List(20) {
                        TestMessage(
                            properties = message("Message $it").properties + (0x1000 to string("x".repeat(5000))),
                            recipients = listOf(mapOf(0x3001 to string("Name"))),
                            attachments = listOf(attachment),
                        )
                    },
                ),
            ),
        ).toByteArray()
        val random = Random(42)

        repeat(3000) {
            val damagedContent = content.copyOf(if (it % 10 == 0) random.nextInt(content.size) else content.size)
            repeat(random.nextInt(1, 30)) {
                if (damagedContent.isNotEmpty()) {
                    damagedContent[random.nextInt(damagedContent.size)] = random.nextInt().toByte()
                }
            }

            // Act
            try {
                PstFile.open(sourceOf(damagedContent)).use { file -> file.readEverything() }
            } catch (_: PstException) {
                // Everything else makes this test fail.
            }
        }
    }

    @Test
    fun `damaged message should not affect others`() {
        // Arrange
        val source = TestPst(PstWriter(encoding = BlockEncoding.NONE))
            .build(listOf(TestFolder("Inbox", listOf(message("First"), message("Second"), message("Third")))))
        val content = source.toByteArray()
        val position = content.indexOf("Second".toByteArray(Charsets.UTF_16LE))
        // Overwrites the beginning of the block.
        content.fill(0, position / 64 * 64, position / 64 * 64 + 64)

        // Act
        val testSubject = PstFile.open(sourceOf(content))
        val results = testSubject.readFolders().single().messageIds
            .map { runCatching { testSubject.readMessage(it).subject } }

        // Assert
        assertThat(results).hasSize(3)
        assertThat(results[0].getOrNull()).isEqualTo("First")
        assertThat(results[1].exceptionOrNull()).isNotNull().isInstanceOf<PstException.Damaged>()
        assertThat(results[2].getOrNull()).isEqualTo("Third")
    }

    @Test
    fun `data referring to the same block many times should be rejected`() {
        // Arrange
        val writer = PstWriter()
        val blockId = writer.addBlock(ByteArray(8000))
        val listId = writer.addDataTreeBlock(level = 1, size = 8_000_000, List(1000) { blockId })
        val treeId = writer.addDataTreeBlock(level = 2, size = Int.MAX_VALUE, List(1000) { listId })
        writer.addNode(id = 0x21, dataId = treeId)

        // Act + Assert
        assertFailure { writer.build().open() }.isInstanceOf<PstException.Damaged>()
    }

    private fun PstFile.readSubjects(): List<String?> {
        return readFolders().flatMap { folder -> folder.messageIds.map { readMessage(it).subject } }
    }

    private fun PstFile.readEverything() {
        readFolders().forEach { folder ->
            folder.messageIds.forEach { id ->
                try {
                    readMessage(id).readEverything()
                } catch (_: PstException) {
                    // Continue with the next message.
                }
            }
        }
    }

    private fun PstMessage.readEverything() {
        messageClass
        subject
        from
        sentTime
        readBody()
        readRecipients()
        readAttachments().forEach { attachment ->
            attachment.name
            attachment.openData()?.copyTo(OutputStream.nullOutputStream())
            attachment.readMessage()?.readEverything()
        }
    }

    private fun sourceOf(content: ByteArray) = TestSource(TreeMap(mapOf(0L to content)), content.size.toLong())

    private fun ByteArray.indexOf(other: ByteArray): Int {
        return (0..size - other.size).first { start -> other.indices.all { this[start + it] == other[it] } }
    }
}
