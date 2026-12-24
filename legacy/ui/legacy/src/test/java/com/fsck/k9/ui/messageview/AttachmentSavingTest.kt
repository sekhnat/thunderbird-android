package com.fsck.k9.ui.messageview

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.eygraber.uri.Uri
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.file.FileSaveError
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile
import net.thunderbird.core.preference.download.DownloadLocation
import net.thunderbird.core.preference.download.DownloadSettings
import org.junit.Test

private const val FOLDER_URI = "content://documents.example/tree/root"

class AttachmentSavingTest {
    @Test
    fun `should save to the location in the settings`() {
        val fileSaver = FakeFileSaver()

        assertThat(DownloadSettings().toSaveLocation(fileSaver)).isEqualTo(SaveLocation.Downloads)
        assertThat(DownloadSettings(DownloadLocation.Folder, FOLDER_URI).toSaveLocation(fileSaver))
            .isEqualTo(SaveLocation.Folder(Uri.parse(FOLDER_URI)))
    }

    @Test
    fun `should ask if there is no usable location`() {
        val fileSaver = FakeFileSaver(isDownloadsSupported = false)

        assertThat(DownloadSettings().toSaveLocation(fileSaver)).isNull()
        assertThat(DownloadSettings(DownloadLocation.Folder, folderUri = null).toSaveLocation(fileSaver)).isNull()
        assertThat(DownloadSettings(DownloadLocation.AskEveryTime).toSaveLocation(fileSaver)).isNull()
    }

    @Test
    fun `should continue when a file could not be saved`() = runTest {
        // Arrange
        val outcomes = listOf(
            Outcome.Success(SavedFile("1")),
            Outcome.Failure(FileSaveError.WriteFailed),
            Outcome.Failure(FileSaveError.FolderUnavailable),
            Outcome.Success(SavedFile("4")),
        )

        // Act
        val result = saveAll(outcomes) { it }

        // Assert
        assertThat(result).isEqualTo(SaveAllResult(savedCount = 2, failedCount = 2))
    }

    @Test
    fun `should stop when the folder is not available`() = runTest {
        // Arrange
        val items = mutableListOf<Int>()

        // Act
        val result = saveAll(listOf(1, 2, 3)) { item ->
            items.add(item)
            Outcome.Failure(FileSaveError.FolderUnavailable)
        }

        // Assert
        assertThat(result).isEqualTo(SaveAllResult(isFolderUnavailable = true))
        assertThat(items).containsExactly(1)
    }
}
