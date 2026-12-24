package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.internet.BinaryTempFileBody
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeMessageHelper
import com.fsck.k9.mail.internet.MimeUtility
import com.fsck.k9.mail.internet.TextBody
import java.io.File
import kotlin.test.Test
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
import net.thunderbird.feature.mail.message.MessageIdFactory
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class FileUndoDraftStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val accountId = AccountIdFactory.create()
    private val messageId = MessageIdFactory.create()
    private val directory by lazy { File(temporaryFolder.root, "unsent") }
    private val testSubject by lazy { FileUndoDraftStore(directory, TestLogger()) }

    @Before
    fun setUp() {
        BinaryTempFileBody.setTempDirectory(temporaryFolder.newFolder())
    }

    @Test
    fun `should load what was saved`() {
        // Arrange
        val relatedMessage = MessageReference(accountId, LegacyFolderIdFactory.of(accountId.value, 1), "uid")
        val draft = createDraft().copy(
            plaintextSubject = "Sübject",
            relatedMessage = relatedMessage,
            relatedFlag = Flag.ANSWERED,
            changedFlag = Flag.ANSWERED,
        )

        // Act
        testSubject.save(accountId, messageId, draft)
        val result = testSubject.load(accountId, messageId)

        // Assert
        assertThat(result).isNotNull()
        checkNotNull(result)
        assertThat(result.copy(message = draft.message)).isEqualTo(draft)
        assertThat(result.message.subject).isEqualTo("Draft subject")
        assertThat(result.message.getHeader("BCC").single()).isEqualTo("hidden@domain.example")
        assertThat(result.message.isSet(Flag.DRAFT)).isTrue()
        assertThat(readText(result.message)).isEqualTo("Text with ümlauts")
    }

    @Test
    fun `should load a draft without additional information`() {
        val draft = createDraft()

        testSubject.save(accountId, messageId, draft)

        assertThat(testSubject.load(accountId, messageId)?.copy(message = draft.message)).isEqualTo(draft)
    }

    @Test
    fun `should return null when there is no draft or it is damaged`() {
        assertThat(testSubject.load(accountId, messageId)).isNull()

        testSubject.save(accountId, messageId, createDraft())
        directory.walk().single { it.isFile }.writeBytes(byteArrayOf(0, 0, 0, 1, 0, 0))
        assertThat(testSubject.load(accountId, messageId)).isNull()
    }

    @Test
    fun `should only delete the requested drafts`() {
        // Arrange
        val otherAccountId = AccountIdFactory.create()
        val messageIds = List(3) { MessageIdFactory.create() }
        messageIds.forEach { testSubject.save(accountId, it, createDraft()) }
        testSubject.save(otherAccountId, messageId, createDraft())

        // Act
        testSubject.delete(accountId, messageIds[0])
        testSubject.deleteOthers(accountId, setOf(messageIds[1]))

        // Assert
        assertThat(testSubject.load(accountId, messageIds[0])).isNull()
        assertThat(testSubject.load(accountId, messageIds[1])).isNotNull()
        assertThat(testSubject.load(accountId, messageIds[2])).isNull()
        assertThat(testSubject.load(otherAccountId, messageId)).isNotNull()
    }

    private fun readText(message: Message): String {
        return MimeUtility.decodeBody(message.body, TestLogger()).use { it.readBytes().decodeToString() }
    }

    private fun createDraft(): UndoDraft {
        val message = MimeMessage.create().apply {
            setSubject("Draft subject")
            setHeader("BCC", "hidden@domain.example")
            setFlag(Flag.DRAFT, true)
        }
        MimeMessageHelper.setBody(message, TextBody("Text with ümlauts"))
        return UndoDraft(message, null, null, null, null)
    }
}
