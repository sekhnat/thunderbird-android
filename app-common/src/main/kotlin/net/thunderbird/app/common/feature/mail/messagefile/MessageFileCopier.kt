package net.thunderbird.app.common.feature.mail.messagefile

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.mail.messagefile.MessageFileError

private const val TAG = "MessageFileCopier"
private const val MAX_FILE_SIZE = 200L * 1024 * 1024

/**
 * Copies files of other apps, because the access to them can end at any time.
 */
internal class MessageFileCopier(
    private val contentResolver: ContentResolver,
    private val storage: MessageFileStorage,
    private val logger: Logger,
    private val maxSize: Long = MAX_FILE_SIZE,
) {
    /**
     * @return `null` if the file was copied.
     */
    fun copy(uri: Uri, file: File): MessageFileError? = try {
        // Otherwise other apps could make this app open its own private files.
        val inputStream = if (uri.scheme ==
            ContentResolver.SCHEME_CONTENT
        ) {
            contentResolver.openInputStream(uri)
        } else {
            null
        }
        when {
            inputStream == null -> MessageFileError.UNAVAILABLE
            inputStream.use { it.copyTo(file) } -> null
            else -> MessageFileError.TOO_LARGE
        }
    } catch (e: IOException) {
        handleException(e)
    } catch (e: SecurityException) {
        handleException(e)
    }

    private fun InputStream.copyTo(file: File): Boolean = file.outputStream().use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var size = 0L
        while (size <= maxSize) {
            val count = read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            size += count
        }
        size <= maxSize
    }

    private fun handleException(exception: Exception): MessageFileError {
        logger.warn(TAG) { "Failed to open a file: ${exception::class.simpleName}" }
        return if (storage.isAlmostFull) MessageFileError.STORAGE_FULL else MessageFileError.UNAVAILABLE
    }
}
