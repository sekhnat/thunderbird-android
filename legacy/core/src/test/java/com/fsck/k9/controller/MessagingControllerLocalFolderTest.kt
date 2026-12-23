package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.Backend
import com.fsck.k9.controller.MessagingControllerCommands.PendingMarkAllAsRead
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStore
import com.fsck.k9.mailstore.LocalStoreProvider
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.notification.testing.fake.FakeNotificationManager
import net.thunderbird.legacy.core.StubLocalDeleteOperationDecider
import net.thunderbird.legacy.core.mailstore.folder.FakeLocalMessageUidPrefixProvider
import net.thunderbird.legacy.core.mailstore.folder.FakeOutboxFolderManager
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RuntimeEnvironment

class MessagingControllerLocalFolderTest : K9RobolectricTest() {
    private val message = mock<LocalMessage>()
    private val localFolder = mock<LocalFolder> {
        on { getMessages(false) } doReturn listOf(message)
    }
    private val localStore = mock<LocalStore> {
        on { getFolder(any<FolderId>()) } doReturn localFolder
        on { pendingCommands } doReturn emptyList()
    }
    private val backend = mock<Backend> {
        on { supportsFlags } doReturn true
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
    fun `marking all messages as read should not affect the server if the folder only exists on this device`() {
        // Arrange
        whenever(localFolder.isLocalOnly).thenReturn(true)

        // Act
        testSubject.processPendingMarkAllAsRead(PendingMarkAllAsRead.create(FOLDER_ID), ACCOUNT_ID)

        // Assert
        verify(message).setFlag(Flag.SEEN, true)
        verify(backend, never()).markAllAsRead(anyOrNull())
    }

    @Test
    fun `marking all messages as read should affect the server`() {
        // Arrange
        whenever(localFolder.serverId).thenReturn("folder")

        // Act
        testSubject.processPendingMarkAllAsRead(PendingMarkAllAsRead.create(FOLDER_ID), ACCOUNT_ID)

        // Assert
        verify(message).setFlag(Flag.SEEN, true)
        verify(backend).markAllAsRead("folder")
    }

    private fun createMessagingController(): MessagingController {
        val localStoreProvider = mock<LocalStoreProvider> {
            on { getInstance(ACCOUNT_ID) } doReturn localStore
        }
        val backendManager = mock<BackendManager> {
            on { getBackend(ACCOUNT_ID) } doReturn backend
        }
        return MessagingController(
            RuntimeEnvironment.getApplication(),
            mock(),
            mock(),
            localStoreProvider,
            backendManager,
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
            FakeLegacyAccountManager(listOf(FakeLegacyAccount.create(ACCOUNT_ID))),
        )
    }

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val FOLDER_ID = FolderIdFactory.create()
    }
}
