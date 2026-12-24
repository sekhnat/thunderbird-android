package net.thunderbird.core.preference.download

import assertk.assertThat
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.core.preference.storage.InMemoryStorage
import net.thunderbird.core.preference.storage.Storage
import net.thunderbird.core.preference.storage.StorageEditor
import net.thunderbird.core.preference.storage.StorageProvider

class DefaultDownloadSettingsPreferenceManagerTest {
    private val storageProvider = FakeStorageProvider()

    @Test
    fun `should use the downloads folder by default`() = runTest {
        val testSubject = createTestSubject()

        assertThat(testSubject.getConfig()).isEqualTo(DownloadSettings(DownloadLocation.Downloads, folderUri = null))
    }

    @Test
    fun `should keep the latest settings after a restart`() = runTest {
        // Arrange
        val testSubject = createTestSubject()
        val settings = DownloadSettings(DownloadLocation.Folder, "content://provider/tree/private")

        // Act
        testSubject.save(DownloadSettings(DownloadLocation.AskEveryTime))
        testSubject.save(settings)
        advanceUntilIdle()

        // Assert
        assertThat(testSubject.getConfig()).isEqualTo(settings)
        assertThat(createTestSubject().getConfig()).isEqualTo(settings)
    }

    @Test
    fun `should use the downloads folder when the stored value is unknown`() = runTest {
        storageProvider.values["downloadLocation"] = "Elsewhere"

        assertThat(createTestSubject().getConfig().location).isEqualTo(DownloadLocation.Downloads)
    }

    @Test
    fun `should not reveal the folder in logs`() {
        val settings = DownloadSettings(DownloadLocation.Folder, "content://provider/tree/private")

        assertThat(settings.toString()).doesNotContain("private")
    }

    private fun TestScope.createTestSubject() = DefaultDownloadSettingsPreferenceManager(
        storageProvider = storageProvider,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        scope = this,
    )
}

private class FakeStorageProvider : StorageProvider {
    val values = mutableMapOf<String, String>()

    override val storage: Storage
        get() = InMemoryStorage(values.toMap(), TestLogger())

    override fun createStorageEditor(): StorageEditor = object : StorageEditor {
        override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())
        override fun putInt(key: String, value: Int) = putString(key, value.toString())
        override fun putLong(key: String, value: Long) = putString(key, value.toString())
        override fun putString(key: String, value: String?) = apply {
            if (value == null) values.remove(key) else values[key] = value
        }
        override fun remove(key: String) = putString(key, null)
        override fun commit() = true
    }
}
