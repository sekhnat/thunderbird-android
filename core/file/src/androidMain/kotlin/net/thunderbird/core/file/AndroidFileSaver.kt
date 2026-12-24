package net.thunderbird.core.file

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.eygraber.uri.toAndroidUri
import com.eygraber.uri.toKmpUri
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.core.outcome.Outcome
import com.eygraber.uri.Uri as KmpUri

private const val TAG = "AndroidFileSaver"
private const val DEFAULT_FILE_NAME = "file"

/**
 * Uses [MediaStore] for downloads, which needs no permission since Android 10, and [DocumentsContract] for a folder the
 * user has given access to.
 */
class AndroidFileSaver(
    private val contentResolver: ContentResolver,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FileSaver {
    override val isDownloadsSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    override suspend fun save(
        location: SaveLocation,
        fileName: String,
        mimeType: String,
        writeContent: suspend (destinationUri: KmpUri) -> Boolean,
    ): Outcome<SavedFile, FileSaveError> = withContext(NonCancellable + ioDispatcher) {
        val target = createTarget(location)
        val name = sanitizeFileName(fileName).ifEmpty { DEFAULT_FILE_NAME }
        val uri = target?.create(name, mimeType)
            ?: return@withContext Outcome.Failure(FileSaveError.FolderUnavailable)

        val isWritten = runOrNull("write a file") { writeContent(uri.toKmpUri()) } == true
        val savedName = if (isWritten) target.finish(uri, name) else null
        if (savedName != null) {
            Outcome.Success(SavedFile(savedName))
        } else {
            runOrNull("delete an incomplete file") { target.delete(uri) }
            Outcome.Failure(FileSaveError.WriteFailed)
        }
    }

    override suspend fun getFolderName(folder: SaveLocation.Folder): String? = withContext(ioDispatcher) {
        runOrNull("read the name of a folder") { queryName(folder.toDocumentUri(), Document.COLUMN_DISPLAY_NAME) }
    }

    /**
     * Android adds a number to the name if the file already exists, but fails when there are more than 32 of them. In
     * that case, the name with the current time is used.
     */
    private inline fun <T> tryNames(action: String, name: String, block: (name: String) -> T?): T? {
        return runOrNull(action) { block(name) } ?: runOrNull(action) { block(addTime(name)) }
    }

    private fun addTime(name: String): String {
        val extension = name.substringAfterLast('.', missingDelimiterValue = "")
            .let { if (it.isEmpty()) "" else ".$it" }
        val time = SimpleDateFormat("yyyy-MM-dd HH-mm-ss-SSS", Locale.US).format(Date())
        return "${name.removeSuffix(extension)} $time$extension"
    }

    private fun createTarget(location: SaveLocation): Target? = when (location) {
        SaveLocation.Downloads -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) DownloadsTarget() else null
        }

        is SaveLocation.Folder -> FolderTarget(location)
    }

    /**
     * Content providers report problems with various exceptions. Their messages can contain names of files and folders,
     * so only the type is logged.
     */
    private inline fun <T> runOrNull(action: String, block: () -> T?): T? {
        val exception = try {
            return block()
        } catch (e: IOException) {
            e
        } catch (e: SecurityException) {
            e
        } catch (e: IllegalArgumentException) {
            e
        } catch (e: IllegalStateException) {
            e
        } catch (e: UnsupportedOperationException) {
            e
        }
        logger.warn(TAG) { "Failed to $action: ${exception::class.simpleName}" }
        return null
    }

    private fun queryName(uri: Uri, column: String): String? {
        return contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun SaveLocation.Folder.toDocumentUri(): Uri {
        val treeUri = uri.toAndroidUri()
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
    }

    private interface Target {
        fun create(name: String, mimeType: String): Uri?

        /** @return The final name of the file, or `null` if it isn't available to the user. */
        fun finish(uri: Uri, name: String): String?
        fun delete(uri: Uri)
    }

    /**
     * Other apps don't see the file until it is finished.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private inner class DownloadsTarget : Target {
        override fun create(name: String, mimeType: String): Uri? = tryNames("create a download", name) { newName ->
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collectionUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            contentResolver.insert(collectionUri, values)
        }

        /** The file only gets its final name here, so this can fail because of existing files, too. */
        override fun finish(uri: Uri, name: String): String? = tryNames("finish a download", name) { newName ->
            val values = ContentValues().apply {
                if (newName != name) put(MediaStore.MediaColumns.DISPLAY_NAME, newName)
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            val isFinished = contentResolver.update(uri, values, null, null) > 0
            if (isFinished) queryName(uri, MediaStore.MediaColumns.DISPLAY_NAME) ?: newName else null
        }

        override fun delete(uri: Uri) {
            contentResolver.delete(uri, null, null)
        }
    }

    private inner class FolderTarget(private val folder: SaveLocation.Folder) : Target {
        override fun create(name: String, mimeType: String): Uri? = tryNames("create a file", name) { newName ->
            DocumentsContract.createDocument(contentResolver, folder.toDocumentUri(), mimeType, newName)
        }

        override fun finish(uri: Uri, name: String): String {
            return runOrNull("read the name of a file") { queryName(uri, Document.COLUMN_DISPLAY_NAME) } ?: name
        }

        override fun delete(uri: Uri) {
            DocumentsContract.deleteDocument(contentResolver, uri)
        }
    }
}
