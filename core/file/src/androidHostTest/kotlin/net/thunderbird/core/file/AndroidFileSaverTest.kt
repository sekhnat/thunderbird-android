package net.thunderbird.core.file

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore.MediaColumns
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.each
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.matches
import com.eygraber.uri.toAndroidUri
import com.eygraber.uri.toKmpUri
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.components.core.logging.testing.TestLogger
import net.thunderbird.components.core.outcome.Outcome
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val DOCUMENTS_AUTHORITY = "documents.example"

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AndroidFileSaverTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val mediaProvider = Robolectric.buildContentProvider(FakeMediaProvider::class.java)
        .create(ProviderInfo().apply { authority = "media" }).get()
    private val documentsProvider = Robolectric.buildContentProvider(FakeDocumentsProvider::class.java)
        .create(ProviderInfo().apply { authority = DOCUMENTS_AUTHORITY }).get()
    private val folder =
        SaveLocation.Folder(DocumentsContract.buildTreeDocumentUri(DOCUMENTS_AUTHORITY, "root").toKmpUri())
    private val testSubject =
        AndroidFileSaver(context.contentResolver, TestLogger(), ioDispatcher = UnconfinedTestDispatcher())

    @Test
    fun `should show a download to other apps after it was written`() = runTest {
        // Arrange
        var isPendingWhileWriting: Any? = null

        // Act
        val result = testSubject.save(SaveLocation.Downloads, "invoice.pdf", "application/pdf") {
            isPendingWhileWriting = mediaProvider.files.values.single()[MediaColumns.IS_PENDING]
            true
        }

        // Assert
        assertThat(result).isEqualTo(Outcome.Success(SavedFile("invoice.pdf")))
        assertThat(isPendingWhileWriting).isEqualTo(1)
        val file = mediaProvider.files.values.single()
        assertThat(file[MediaColumns.IS_PENDING]).isEqualTo(0)
        assertThat(file[MediaColumns.MIME_TYPE]).isEqualTo("application/pdf")
        assertThat(file[MediaColumns.RELATIVE_PATH]).isEqualTo("Download")
    }

    @Test
    fun `should return the name that was given to the file`() = runTest {
        mediaProvider.finalName = "invoice (1).pdf"
        documentsProvider.finalName = "invoice (2).pdf"

        val download = testSubject.save(SaveLocation.Downloads, "invoice.pdf", "application/pdf") { true }
        val document = testSubject.save(folder, "invoice.pdf", "application/pdf") { true }

        assertThat(download).isEqualTo(Outcome.Success(SavedFile("invoice (1).pdf")))
        assertThat(document).isEqualTo(Outcome.Success(SavedFile("invoice (2).pdf")))
    }

    @Test
    fun `should add the time to the name if Android can't find a free number`() = runTest {
        // Arrange
        mediaProvider.unavailableName = "invoice.pdf"
        documentsProvider.unavailableName = "invoice.pdf"

        // Act
        val results = listOf(SaveLocation.Downloads, folder).map { location ->
            testSubject.save(location, "invoice.pdf", "application/pdf") { true }
        }

        // Assert
        assertThat(results).each { result ->
            result.isInstanceOf<Outcome.Success<SavedFile>>()
                .transform { it.data.name }
                .matches(Regex("invoice \\d{4}-\\d\\d-\\d\\d \\d\\d-\\d\\d-\\d\\d-\\d{3}\\.pdf"))
        }
    }

    @Test
    fun `should not use unsafe names`() = runTest {
        testSubject.save(SaveLocation.Downloads, "../../DCIM/a.jpg", "image/jpeg") { true }
        testSubject.save(folder, "..", "image/jpeg") { true }

        assertThat(mediaProvider.files.values.map { it[MediaColumns.DISPLAY_NAME] })
            .containsExactly("_._.._DCIM_a.jpg")
        assertThat(documentsProvider.files.values.toList()).containsExactly("file")
    }

    @Test
    fun `should delete the file if its content could not be written`() = runTest {
        val failures = listOf<suspend () -> Boolean>(
            { false },
            { throw IOException("full") },
            { throw FileNotFoundException() },
            { throw SecurityException() },
        )

        for (location in listOf(SaveLocation.Downloads, folder)) {
            for (failure in failures) {
                val result = testSubject.save(location, "a.txt", "text/plain") { failure() }

                assertThat(result).isEqualTo(Outcome.Failure(FileSaveError.WriteFailed))
            }
        }
        assertThat(mediaProvider.files).isEmpty()
        assertThat(documentsProvider.files).isEmpty()
    }

    @Test
    fun `should finish the file when the coroutine is cancelled`() = runTest {
        // Arrange
        val continueWriting = CompletableDeferred<Unit>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            testSubject.save(SaveLocation.Downloads, "a.txt", "text/plain") {
                continueWriting.await()
                true
            }
        }

        // Act
        job.cancel()
        continueWriting.complete(Unit)
        job.join()

        // Assert
        assertThat(mediaProvider.files.values.single()[MediaColumns.IS_PENDING]).isEqualTo(0)
    }

    @Test
    fun `should report a folder that was deleted or is not accessible`() = runTest {
        for (exception in listOf(FileNotFoundException(), SecurityException(), IllegalArgumentException())) {
            documentsProvider.exception = exception

            val result = testSubject.save(folder, "a.txt", "text/plain") { error("Nothing to write to") }

            assertThat(result).isEqualTo(Outcome.Failure(FileSaveError.FolderUnavailable))
            assertThat(testSubject.getFolderName(folder)).isNull()
        }
    }

    @Test
    fun `should return the name of a folder`() = runTest {
        assertThat(testSubject.getFolderName(folder)).isEqualTo("Mail")
    }

    @Test
    fun `should support downloads since Android 10`() {
        assertThat(testSubject.isDownloadsSupported).isTrue()
    }

    @Test
    @Config(sdk = [28])
    fun `should not support downloads on Android 9`() = runTest {
        val result = testSubject.save(SaveLocation.Downloads, "a.txt", "text/plain") { true }

        assertThat(testSubject.isDownloadsSupported).isFalse()
        assertThat(result).isEqualTo(Outcome.Failure(FileSaveError.FolderUnavailable))
    }

    @Test
    fun `should call back with the URI of the file`() = runTest {
        var uri: Uri? = null

        testSubject.save(folder, "a.txt", "text/plain") {
            uri = it.toAndroidUri()
            true
        }

        assertThat(uri).isEqualTo(documentsProvider.files.keys.single())
    }
}

private abstract class FakeProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0

    protected fun createCursor(column: String, value: String?): Cursor {
        return MatrixCursor(arrayOf(column)).apply { if (value != null) addRow(arrayOf(value)) }
    }
}

private class FakeMediaProvider : FakeProvider() {
    val files = mutableMapOf<Long, ContentValues>()
    var finalName: String? = null
    var unavailableName: String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val id = files.size + 1L
        files[id] = ContentValues(values)
        return ContentUris.withAppendedId(uri, id)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
        val file = files.getValue(ContentUris.parseId(uri))
        val newFile = ContentValues(file).apply { putAll(values) }
        // Like Android, which doesn't check the final name before this
        check(newFile.getAsString(MediaColumns.DISPLAY_NAME) != unavailableName) { "Failed to build unique file" }
        file.putAll(newFile)
        return 1
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        return if (files.remove(ContentUris.parseId(uri)) != null) 1 else 0
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val column = projection!!.single()
        return createCursor(column, finalName ?: files[ContentUris.parseId(uri)]?.getAsString(column))
    }
}

private class FakeDocumentsProvider : FakeProvider() {
    val files = mutableMapOf<Uri, String>()
    var finalName: String? = null
    var unavailableName: String? = null
    var exception: Exception? = null

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        exception?.let { throw it }
        @Suppress("DEPRECATION")
        val uri = extras!!.getParcelable<Uri>("uri")!!
        return when (method) {
            "android:createDocument" -> {
                if (extras.getString("_display_name") == unavailableName) throw FileNotFoundException()
                val fileUri = DocumentsContract.buildDocumentUriUsingTree(uri, "file${files.size}")
                files[fileUri] = extras.getString("_display_name")!!
                Bundle().apply { putParcelable("uri", fileUri) }
            }

            "android:deleteDocument" -> {
                files.remove(uri)
                Bundle()
            }

            else -> error("Unexpected method: $method")
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        exception?.let { throw it }
        val isFolder = DocumentsContract.getDocumentId(uri) == "root"
        return createCursor(projection!!.single(), if (isFolder) "Mail" else finalName ?: files[uri])
    }
}
