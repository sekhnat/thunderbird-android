package net.thunderbird.app.common.feature.mail.outlookimport

import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.FolderMapper
import app.k9mail.legacy.mailstore.ListenableMessageStore
import app.k9mail.legacy.mailstore.MessageStore
import app.k9mail.legacy.mailstore.MessageStoreFactory
import app.k9mail.legacy.mailstore.MessageStoreManager
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEqualTo
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import net.thunderbird.app.common.feature.mail.FakeData
import net.thunderbird.core.android.account.fake.FakeLegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.outlookimport.ImportedFile
import org.junit.Test

class OutlookFoldersTest {
    private val messageStore = InMemoryFolderStore()
    private val accountId = FakeData.legacyAccount.id

    @Test
    fun `folders should be created below a folder for the file`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        testSubject.getOrCreate(accountId, "id", "archive", 1, listOf("Inbox"))
        testSubject.getOrCreate(accountId, "id", "archive", 2, listOf("Inbox", "A/B"))

        // Assert
        assertThat(messageStore.names).containsExactly(
            "Outlook import/archive/Inbox",
            "Outlook import/archive/Inbox/A_B",
        )
    }

    @Test
    fun `path delimiter of the account should be used`() {
        // Arrange
        val testSubject = createTestSubject(delimiter = ".")

        // Act
        testSubject.getOrCreate(accountId, "id", "archive.2020", 1, listOf("Inbox", "A/B"))

        // Assert
        assertThat(messageStore.names).containsExactly("Outlook import.archive_2020.Inbox.A/B")
    }

    @Test
    fun `importing the same file again should use the same folders`() {
        // Arrange
        val testSubject = createTestSubject()
        val folderId = testSubject.getOrCreate(accountId, "id", "archive", 1, listOf("Inbox"))

        // Act
        val sameFolderId = testSubject.getOrCreate(accountId, "id", "renamed", 1, listOf("Inbox"))
        testSubject.getOrCreate(accountId, "id", "renamed", 2, listOf("Sent"))

        // Assert
        assertThat(sameFolderId).isEqualTo(folderId)
        assertThat(messageStore.names)
            .containsExactly("Outlook import/archive/Inbox", "Outlook import/archive/Sent")
    }

    @Test
    fun `different files and folders with the same name should not be mixed up`() {
        // Arrange
        val testSubject = createTestSubject()

        // Act
        val folderId = testSubject.getOrCreate(accountId, "id1", "archive", 1, listOf("Inbox"))
        val otherFolderId = testSubject.getOrCreate(accountId, "id2", "Archive", 1, listOf("Inbox"))
        testSubject.getOrCreate(accountId, "id1", "archive", 2, listOf("inbox"))

        // Assert
        assertThat(otherFolderId).isNotEqualTo(folderId)
        assertThat(messageStore.names).containsExactly(
            "Outlook import/archive/Inbox",
            "Outlook import/Archive (2)/Inbox",
            "Outlook import/archive/inbox (2)",
        )
    }

    @Test
    fun `only folders of the file should be deleted`() {
        // Arrange
        val testSubject = createTestSubject()
        messageStore.addFolder("Inbox", isLocalOnly = false)
        messageStore.addFolder("Outbox", isLocalOnly = true)
        testSubject.getOrCreate(accountId, "id1", "b", 1, listOf("Inbox"))
        testSubject.getOrCreate(accountId, "id1", "b", 2, listOf("Sent"))
        testSubject.getOrCreate(accountId, "id2", "a", 1, listOf("Inbox"))

        // Act
        val importedFiles = testSubject.getImportedFiles(accountId)
        testSubject.delete(accountId, "id1")

        // Assert
        assertThat(importedFiles).containsExactly(ImportedFile("id2", "a", 10), ImportedFile("id1", "b", 20))
        assertThat(messageStore.names).containsExactly("Inbox", "Outbox", "Outlook import/a/Inbox")
        testSubject.delete(accountId, "id2")
        assertThat(testSubject.getImportedFiles(accountId)).isEmpty()
    }

    private fun createTestSubject(delimiter: String = "/") = OutlookFolders(
        messageStoreManager = MessageStoreManager(
            object : MessageStoreFactory {
                override fun create(accountId: AccountId) = ListenableMessageStore(messageStore, Dispatchers.Unconfined)
            },
        ),
        accountManager = FakeLegacyAccountManager(
            listOf(FakeData.legacyAccount.copy(folderPathDelimiter = delimiter)),
        ),
        getRootName = { "Outlook import" },
    )
}

private inline fun <reified T : Any> notImplemented(): T {
    return Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        error("Unexpected call: ${method.name}")
    } as T
}

private class InMemoryFolderStore : MessageStore by notImplemented() {
    private val folders = mutableListOf<TestFolder>()
    private val extraValues = mutableMapOf<Pair<FolderId, String>, Any?>()
    val names: List<String> get() = folders.map { it.name }

    fun addFolder(name: String, isLocalOnly: Boolean): FolderId {
        return TestFolder(FolderIdFactory.create(), name, isLocalOnly).also(folders::add).id
    }

    override fun createLocalFolder(name: String): FolderId = addFolder(name, isLocalOnly = true)

    override fun deleteLocalFolder(folderId: FolderId) {
        folders.removeAll { it.id == folderId }
    }

    override fun <T> getFolders(excludeLocalOnly: Boolean, mapper: FolderMapper<T>): List<T> {
        return folders.filterNot { excludeLocalOnly && it.isLocalOnly }.map(mapper::map)
    }

    override fun getMessageCount(folderId: FolderId): Int = 10

    override fun getFolderExtraString(folderId: FolderId, name: String) = extraValues[folderId to name] as String?

    override fun setFolderExtraString(folderId: FolderId, name: String, value: String?) {
        extraValues[folderId to name] = value
    }

    override fun getFolderExtraNumber(folderId: FolderId, name: String) = extraValues[folderId to name] as Long?

    override fun setFolderExtraNumber(folderId: FolderId, name: String, value: Long) {
        extraValues[folderId to name] = value
    }
}

private class TestFolder(
    override val id: FolderId,
    override val name: String,
    override val isLocalOnly: Boolean,
) : FolderDetailsAccessor by notImplemented()
