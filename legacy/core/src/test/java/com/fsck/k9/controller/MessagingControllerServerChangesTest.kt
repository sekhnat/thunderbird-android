package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageStoreManager
import app.k9mail.legacy.message.controller.MessageReference
import app.k9mail.legacy.message.controller.MessagingListener
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.Backend
import com.fsck.k9.controller.MessagingControllerCommands.PendingCommand
import com.fsck.k9.controller.MessagingControllerCommands.PendingMarkAllAsRead
import app.k9mail.legacy.mailstore.ListenableMessageStore
import com.fsck.k9.mail.Part
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStore
import com.fsck.k9.mailstore.LocalStoreProvider
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.android.account.DeletePolicy
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.core.featureflag.FeatureFlagResult
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.MessageId
import net.thunderbird.feature.mail.message.MessageIdFactory
import net.thunderbird.feature.notification.testing.fake.FakeNotificationManager
import net.thunderbird.legacy.core.StubLocalDeleteOperationDecider
import net.thunderbird.legacy.core.mailstore.folder.FakeLocalMessageUidPrefixProvider
import net.thunderbird.legacy.core.mailstore.folder.FakeOutboxFolderManager
import org.junit.After
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RuntimeEnvironment

class MessagingControllerServerChangesTest : K9RobolectricTest() {
    private val pendingCommands = mutableListOf<String>()
    private val localFolder = mock<LocalFolder> {
        on { serverId } doReturn "folder"
        on { folderId } doReturn DRAFTS_FOLDER_ID
    }
    private val draftMessage = mock<LocalMessage> {
        on { id } doReturn DRAFT_ID
        on { uid } doReturn DRAFT_UID
        on { folder } doReturn localFolder
        on { makeMessageReference() } doReturn MessageReference(ACCOUNT_ID, DRAFTS_FOLDER_ID, DRAFT_UID)
    }
    private val localStore = mock<LocalStore> {
        on { getFolder(any<FolderId>()) } doReturn localFolder
        on { addPendingCommand(any()) } doAnswer {
            pendingCommands += it.getArgument<PendingCommand>(0).commandName
        }
        on { pendingCommands } doReturn emptyList()
    }
    private val backend = mock<Backend> {
        on { supportsTrashFolder } doReturn true
        on { supportsMove } doReturn true
        on { supportsFlags } doReturn true
    }
    private val messageStore = mock<ListenableMessageStore> {
        on { getMessageServerId(DRAFT_ID) } doReturn DRAFT_UID
    }
    private var testSubject: MessagingController? = null
    private lateinit var accountManager: FakeLegacyAccountManager

    @After
    fun tearDown() {
        testSubject?.stop()
    }

    @Test
    fun `emptying trash and spam should not delete messages on the server if they should be kept`() {
        // Arrange
        val testSubject = createTestSubject(DeletePolicy.NEVER)

        // Act
        testSubject.emptyTrash(ACCOUNT_ID, null)
        testSubject.emptySpam(ACCOUNT_ID, null)
        testSubject.waitForBackgroundTasks()

        // Assert
        assertThat(pendingCommands).isEmpty()
    }

    @Test
    fun `emptying trash and spam should delete messages on the server if configured`() {
        // Arrange
        val testSubject = createTestSubject(DeletePolicy.ON_DELETE)

        // Act
        testSubject.emptyTrash(ACCOUNT_ID, null)
        testSubject.emptySpam(ACCOUNT_ID, null)
        testSubject.waitForBackgroundTasks()

        // Assert
        assertThat(pendingCommands).containsExactly("empty_trash", "empty_spam")
    }

    @Test
    fun `obsolete drafts should always be deleted on the server`() {
        // Arrange
        val testSubject = createTestSubject(DeletePolicy.NEVER)
        whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(draftMessage))

        // Act
        testSubject.deleteObsoleteDraft(ACCOUNT_ID, DRAFT_ID)
        testSubject.waitForBackgroundTasks()

        // Assert
        assertThat(pendingCommands).containsExactly("delete")
    }

    @Test
    fun `marking all messages as read should not affect the server if the folder only exists on this device`() {
        // Arrange
        val testSubject = createTestSubject()
        whenever(localFolder.isLocalOnly).thenReturn(true)
        whenever(localFolder.getMessages(false)).thenReturn(listOf(draftMessage))

        // Act
        testSubject.processPendingMarkAllAsRead(PendingMarkAllAsRead.create(DRAFTS_FOLDER_ID), ACCOUNT_ID)

        // Assert
        verify(draftMessage).setFlag(Flag.SEEN, true)
        verify(backend, never()).markAllAsRead(any())
    }

    @Test
    fun `marking all messages as read should affect the server`() {
        // Arrange
        val testSubject = createTestSubject()
        whenever(localFolder.getMessages(false)).thenReturn(listOf(draftMessage))

        // Act
        testSubject.processPendingMarkAllAsRead(PendingMarkAllAsRead.create(DRAFTS_FOLDER_ID), ACCOUNT_ID)

        // Assert
        verify(draftMessage).setFlag(Flag.SEEN, true)
        verify(backend).markAllAsRead("folder")
    }

    @Test
    fun `deleting messages should not leave placeholders if the folder only exists on this device`() {
        // Arrange
        val testSubject = createTestSubject()
        val uid = "${FakeLocalMessageUidPrefixProvider().get()}1"
        val message = createMessage(uid)
        val movedMessageIds = mapOf(message.id to DRAFT_ID)
        val placeholder = mock<LocalMessage> {
            on { isSet(Flag.DELETED) } doReturn true
        }
        whenever(localFolder.isLocalOnly).thenReturn(true)
        whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(message))
        whenever(localFolder.getMessage(uid)).thenReturn(placeholder)
        whenever(messageStore.moveMessages(any(), any())).thenReturn(movedMessageIds)

        // Act
        testSubject.deleteMessages(listOf(message.makeMessageReference()))
        testSubject.waitForBackgroundTasks()

        // Assert
        verify(placeholder).destroy()
        assertThat(pendingCommands).isEmpty()
    }

    @Test
    fun `archiving should only hide messages that can be moved on the server`() {
        val testCases = mapOf("1" to true, "${FakeLocalMessageUidPrefixProvider().get()}1" to false)
        for ((uid, isHidden) in testCases) {
            // Arrange
            val testSubject = createTestSubject()
            val message = createMessage(uid)
            whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(message))

            // Act
            testSubject.archiveMessages(listOf(message.makeMessageReference()))

            // Assert
            assertThat(testSubject.isMessageSuppressed(message)).isEqualTo(isHidden)
        }
    }

    @Test
    fun `loading an attachment should fail if the message was completed or removed in the meantime`() {
        // Arrange
        val testSubject = createTestSubject()
        val part = mock<Part>()
        val listener = mock<MessagingListener>()
        whenever(localStore.getFolder("folder")).thenReturn(localFolder)
        whenever(localFolder.addPartToMessage(draftMessage, part)).thenThrow(IllegalStateException("part not found"))

        // Act
        testSubject.loadAttachment(ACCOUNT_ID, draftMessage, part, listener)
        testSubject.waitForBackgroundTasks()

        // Assert
        verify(listener).loadAttachmentFailed(ACCOUNT_ID, draftMessage, part, "part not found")
    }

    @Test
    fun `hiding messages should not change anything until they are removed`() {
        // Arrange
        val controller = createTestSubject()
        val remover = createMessageRemover(controller)
        val message = createMessage("1")
        val removal = createMove(message.makeMessageReference())
        whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(message))

        // Act
        remover.hide(removal)
        controller.waitForBackgroundTasks()

        // Assert
        assertThat(controller.isMessageSuppressed(message)).isEqualTo(true)
        verify(messageStore, never()).moveMessages(any(), any())
        assertThat(pendingCommands).isEmpty()
    }

    @Test
    fun `showing hidden messages should make them visible again`() {
        // Arrange
        val controller = createTestSubject()
        val remover = createMessageRemover(controller)
        val message = createMessage("1")
        val removal = createMove(message.makeMessageReference())
        whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(message))
        remover.hide(removal)

        // Act
        remover.show(removal)

        // Assert
        assertThat(controller.isMessageSuppressed(message)).isEqualTo(false)
    }

    @Test
    fun `removing messages should move them`() {
        // Arrange
        val controller = createTestSubject()
        val remover = createMessageRemover(controller)
        val message = createMessage("1")
        val removal = createMove(message.makeMessageReference())
        whenever(localFolder.getMessagesByReference(any())).thenReturn(listOf(message))
        whenever(localFolder.getMessagesByUids(listOf("1"))).thenReturn(listOf(message))
        val movedMessageIds = mapOf(message.id to DRAFT_ID)
        whenever(messageStore.moveMessages(any(), any())).thenReturn(movedMessageIds)
        whenever(messageStore.getMessageServerIds(any<Collection<MessageId>>()))
            .thenReturn(mapOf(DRAFT_ID to DRAFT_UID))
        remover.hide(removal)

        // Act
        remover.remove(removal)
        controller.waitForBackgroundTasks()

        // Assert
        verify(messageStore).moveMessages(listOf(message.id), DESTINATION_FOLDER_ID)
        assertThat(controller.isMessageSuppressed(message)).isEqualTo(false)
        assertThat(pendingCommands).containsExactly("move_or_copy")
    }

    @Test
    fun `only messages that can be moved to another folder should be removable`() {
        // Arrange
        val remover = createMessageRemover(createTestSubject())
        val movable = MessageReference(ACCOUNT_ID, DRAFTS_FOLDER_ID, "1")
        val localUid = "${FakeLocalMessageUidPrefixProvider().get()}1"
        val notOnServer = MessageReference(ACCOUNT_ID, DRAFTS_FOLDER_ID, localUid)
        val alreadyThere = MessageReference(ACCOUNT_ID, DESTINATION_FOLDER_ID, "2")
        val removedAccount = MessageReference(AccountIdFactory.create(), DRAFTS_FOLDER_ID, "3")

        // Act
        val result = remover.findRemovable(createMove(movable, notOnServer, alreadyThere, removedAccount))
        val emptyResult = remover.findRemovable(createMove(notOnServer, alreadyThere, removedAccount))

        // Assert
        assertThat(result?.messages).isEqualTo(listOf(movable))
        assertThat(emptyResult).isEqualTo(null)
    }

    @Test
    fun `removing messages from the Outbox should not wait because they could be sent`() {
        // Arrange
        val remover = createMessageRemover(createTestSubject())
        val message = MessageReference(ACCOUNT_ID, DRAFTS_FOLDER_ID, "1")
        val outboxMessage = MessageReference(ACCOUNT_ID, OUTBOX_FOLDER_ID, "2")

        // Act
        val result = remover.canWait(MessageRemoval.Delete(listOf(message), isThreads = false))
        val outboxResult = remover.canWait(MessageRemoval.Delete(listOf(message, outboxMessage), isThreads = false))

        // Assert
        assertThat(result).isEqualTo(true)
        assertThat(outboxResult).isEqualTo(false)
    }

    private fun createMove(vararg messages: MessageReference) = MessageRemoval.Move(
        messages = messages.toList(),
        isThreads = false,
        destinationFolderIds = messages.associate { it.accountId to DESTINATION_FOLDER_ID },
    )

    private fun createMessageRemover(messagingController: MessagingController) =
        ControllerMessageRemover(messagingController, accountManager, FakeOutboxFolderManager(OUTBOX_FOLDER_ID))

    private fun createMessage(uid: String): LocalMessage {
        val messageId = MessageIdFactory.create()
        whenever(localFolder.accountId).thenReturn(ACCOUNT_ID)
        return mock<LocalMessage> {
            on { this.id } doReturn messageId
            on { this.uid } doReturn uid
            on { folder } doReturn localFolder
            on { makeMessageReference() } doReturn MessageReference(ACCOUNT_ID, DRAFTS_FOLDER_ID, uid)
        }
    }

    private fun MessagingController.waitForBackgroundTasks() {
        // Tasks can add further tasks to the end of the queue.
        repeat(2) {
            val latch = CountDownLatch(1)
            putBackground("test", null) { latch.countDown() }
            check(latch.await(10, TimeUnit.SECONDS))
        }
    }

    private fun createTestSubject(deletePolicy: DeletePolicy = DeletePolicy.NEVER): MessagingController {
        accountManager = FakeLegacyAccountManager(listOf(createAccount(deletePolicy)))
        val backendManager = mock<BackendManager> {
            on { getBackend(ACCOUNT_ID) } doReturn backend
        }
        val localStoreProvider = mock<LocalStoreProvider> {
            on { getInstance(ACCOUNT_ID) } doReturn localStore
        }
        val messageStoreManager = mock<MessageStoreManager> {
            on { getMessageStore(ACCOUNT_ID) } doReturn messageStore
        }
        return MessagingController(
            RuntimeEnvironment.getApplication(),
            mock(),
            mock(),
            localStoreProvider,
            backendManager,
            messageStoreManager,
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
            FakeOutboxFolderManager(OUTBOX_FOLDER_ID),
            accountManager,
        ).also { testSubject = it }
    }

    private fun createAccount(deletePolicy: DeletePolicy): LegacyAccount {
        return FakeLegacyAccount.create(ACCOUNT_ID).copy(
            deletePolicy = deletePolicy,
            draftsFolderId = DRAFTS_FOLDER_ID,
            trashFolderId = FolderIdFactory.create(),
            spamFolderId = FolderIdFactory.create(),
            archiveFolderId = FolderIdFactory.create(),
        )
    }

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val DRAFTS_FOLDER_ID = FolderIdFactory.create()
        val OUTBOX_FOLDER_ID = FolderIdFactory.create()
        val DESTINATION_FOLDER_ID = FolderIdFactory.create()
        val DRAFT_ID = MessageIdFactory.create()
        const val DRAFT_UID = "1"
    }
}
