package net.thunderbird.library.outlook.pst

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isGreaterThan
import org.junit.Test

class PstValidatorTest {
    @Test
    fun `changes of used parts of a file should be found`() {
        // Arrange
        val target = InMemoryPstTarget()
        PstFileWriter(target, name = "Test").apply {
            val attachment = FakeAttachment("file.bin", data = createData(100_000))
            addMessage(addFolder("Folder"), FakeMessage(subject = "Subject", attachments = listOf(attachment)))
        }.finish()
        val content = target.toByteArray()
        PstValidator(content).validate()
        // The space between the header and the first map is reserved.
        val usedPositions = (0x4200..0x4400 + 253_951 step 7).filter { content[it] != 0.toByte() } + (0..500 step 7)

        // Act
        val undetectedChanges = usedPositions.filter { position ->
            val changedContent = content.copyOf().also { it[position] = (it[position] + 1).toByte() }
            runCatching { PstValidator(changedContent).validate() }.isSuccess
        }

        // Assert
        assertThat(usedPositions.size).isGreaterThan(10_000)
        assertThat(undetectedChanges).isEmpty()
    }
}
