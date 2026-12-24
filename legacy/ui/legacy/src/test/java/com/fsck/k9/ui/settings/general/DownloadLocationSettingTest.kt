package com.fsck.k9.ui.settings.general

import android.content.Context
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.ui.messageview.FakeFileSaver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.core.file.FileSaver
import net.thunderbird.core.preference.download.DownloadLocation
import net.thunderbird.core.preference.download.DownloadSettings
import net.thunderbird.core.preference.download.DownloadSettingsPreferenceManager
import org.junit.Test

class DownloadLocationSettingTest : RobolectricTest() {
    private val contentResolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
    private val preferenceManager = FakeDownloadSettingsPreferenceManager()
    private val folder1 = "content://documents.example/tree/1".toUri()
    private val folder2 = "content://documents.example/tree/2".toUri()

    private val accessibleFolders
        get() = contentResolver.persistedUriPermissions.map { it.uri }

    @Test
    fun `should only keep access to the folder in use`() {
        val testSubject = createTestSubject()

        testSubject.useFolder(folder1)
        assertThat(accessibleFolders).containsExactly(folder1)

        testSubject.useFolder(folder2)
        assertThat(testSubject.location).isEqualTo(DownloadLocation.Folder)
        assertThat(testSubject.folderUri).isEqualTo(folder2)
        assertThat(accessibleFolders).containsExactly(folder2)

        testSubject.useFolder(folder2)
        assertThat(accessibleFolders).containsExactly(folder2)

        testSubject.useDownloads()
        assertThat(testSubject.location).isEqualTo(DownloadLocation.Downloads)
        assertThat(accessibleFolders).isEmpty()
    }

    @Test
    fun `should not fail if access to the old folder was lost`() {
        // Arrange
        preferenceManager.save(DownloadSettings(DownloadLocation.Folder, folder1.toString()))
        val testSubject = createTestSubject()

        // Act
        testSubject.askEveryTime()

        // Assert
        assertThat(testSubject.location).isEqualTo(DownloadLocation.AskEveryTime)
    }

    @Test
    fun `should ask every time if downloads are not supported`() {
        val testSubject = createTestSubject(FakeFileSaver(isDownloadsSupported = false))

        assertThat(testSubject.location).isEqualTo(DownloadLocation.AskEveryTime)
        assertThat(testSubject.availableLocations)
            .containsExactly(DownloadLocation.Folder, DownloadLocation.AskEveryTime)
    }

    private fun createTestSubject(fileSaver: FileSaver = FakeFileSaver()) =
        DownloadLocationSetting(contentResolver, preferenceManager, fileSaver)
}

private class FakeDownloadSettingsPreferenceManager : DownloadSettingsPreferenceManager {
    private val config = MutableStateFlow(DownloadSettings())

    override fun save(config: DownloadSettings) {
        this.config.value = config
    }

    override fun getConfig(): DownloadSettings = config.value
    override fun getConfigFlow(): Flow<DownloadSettings> = config
}
