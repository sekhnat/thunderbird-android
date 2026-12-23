package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStore
import com.fsck.k9.mailstore.LocalStoreProvider
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.MessageIdFactory
import net.thunderbird.feature.notification.testing.fake.FakeNotificationManager
import net.thunderbird.legacy.core.StubLocalDeleteOperationDecider
import net.thunderbird.legacy.core.mailstore.folder.FakeLocalMessageUidPrefixProvider
import net.thunderbird.legacy.core.mailstore.folder.FakeOutboxFolderManager
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RuntimeEnvironment

class ArchiveOperationsTest : K9RobolectricTest() {
    private val localFolder = mock<LocalFolder> {
        on { serverId } doReturn null
        on { folderId } doReturn FOLDER_ID
    }
    private val localStore = mock<LocalStore> {
        on { getFolder(any<FolderId>()) } doReturn localFolder
        on { pendingCommands } doReturn emptyList()
    }
    private lateinit var testSubject: MessagingController

    @Before
    fun setUp() {
        testSubject = createMessagingController()
    }

    @After
    fun tearDown() {
        testSubject.stop()
    }

    @Test
    fun `archiving should not hide messages that only exist on this device`() {
        // Arrange
        val message = createMessage(uid = "${FakeLocalMessageUidPrefixProvider().get()}1")

        // Act
        testSubject.archiveMessages(listOf(message.makeMessageReference()))

        // Assert
        assertThat(testSubject.isMessageSuppressed(message)).isFalse()
    }

    @Test
    fun `archiving should hide messages until they are moved`() {
        // Arrange
        val message = createMessage(uid = "1")

        // Act
        testSubject.archiveMessages(listOf(message.makeMessageReference()))

        // Assert
        assertThat(testSubject.isMessageSuppressed(message)).isTrue()
    }

    private fun createMessage(uid: String): LocalMessage {
        val messageId = MessageIdFactory.create()
        val message = mock<LocalMessage> {
            on { this.id } doReturn messageId
            on { this.uid } doReturn uid
            on { folder } doReturn localFolder
            on { makeMessageReference() } doReturn MessageReference(ACCOUNT_ID, FOLDER_ID, uid)
        }
        whenever(localFolder.accountId).thenReturn(ACCOUNT_ID)
        whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(message))
        return message
    }

    private fun createMessagingController(): MessagingController {
        val account = FakeLegacyAccount.create(ACCOUNT_ID).copy(archiveFolderId = FolderIdFactory.create())
        val localStoreProvider = mock<LocalStoreProvider> {
            on { getInstance(ACCOUNT_ID) } doReturn localStore
        }
        return MessagingController(
            RuntimeEnvironment.getApplication(),
            mock(),
            mock(),
            localStoreProvider,
            mock<BackendManager>(),
            mock<MessageStoreManager>(),
            mock(),
            StubLocalDeleteOperationDecider(),
            FakeLocalMessageUidPrefixProvider(),
            emptyList(),
            { FeatureFlagResult.Disabled },
            TestLogger(),
            TestLogger(),
            FakeNotificationManager(
                emitOnSend = { error("Unexpected notification") },
                emitOnDismissNotification = { error("Unexpected notification dismissal") },
                emitOnDismissId = { error("Unexpected notification dismissal") },
            ),
            FakeOutboxFolderManager(FolderIdFactory.create()),
            FakeLegacyAccountManager(listOf(account)),
        )
    }

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val FOLDER_ID = FolderIdFactory.create()
    }
}
