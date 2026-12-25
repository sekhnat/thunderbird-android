package net.thunderbird.app.common.feature.mail.outlookexport

import assertk.assertThat
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEqualTo
import java.io.RandomAccessFile
import net.thunderbird.library.outlook.pst.FileChannelPstSource
import net.thunderbird.library.outlook.pst.FileChannelPstTarget
import net.thunderbird.library.outlook.pst.PstFile
import net.thunderbird.library.outlook.pst.PstFileWriter
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OutlookFolderTreeTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `folders should have the same structure`() {
        val paths = createFolders("INBOX", "INBOX/Work/2026", "Sent", "Work", "/Odd//Name/", "Inbox/Lower")

        assertThat(paths).containsExactlyInAnyOrder(
            "Eingang",
            "Eingang/Work",
            "Eingang/Work/2026",
            "Sent",
            "Work",
            "Odd",
            "Odd/Name",
            "Eingang/Lower",
        )
    }

    @Test
    fun `same folder should not be created again`() {
        val file = temporaryFolder.newFile()
        RandomAccessFile(file, "rw").use {
            val writer = PstFileWriter(FileChannelPstTarget(it.channel), name = "Test")
            val testSubject = OutlookFolderTree(writer, "/", inboxPath = "INBOX", inboxName = "Eingang")

            assertThat(testSubject.getOrCreate("A/B")).isEqualTo(testSubject.getOrCreate("A/B"))
        }
    }

    private fun createFolders(vararg paths: String): List<String> {
        val file = temporaryFolder.newFile()
        RandomAccessFile(file, "rw").use {
            val writer = PstFileWriter(FileChannelPstTarget(it.channel), name = "Test")
            val testSubject = OutlookFolderTree(writer, "/", inboxPath = "INBOX", inboxName = "Eingang")
            paths.forEach(testSubject::getOrCreate)
            writer.finish()
        }
        return PstFile.open(FileChannelPstSource(RandomAccessFile(file, "r").channel)).readFolders()
            .map { it.path.joinToString("/") }
            .filter { it != "Deleted Items" }
    }
}
