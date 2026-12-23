package net.thunderbird.app.common.feature.mail.outlookimport

import android.content.ContentResolver
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.net.toUri
import java.io.FileInputStream
import java.io.IOException
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.mail.outlookimport.OutlookImportException
import net.thunderbird.library.outlook.pst.FileChannelPstSource
import net.thunderbird.library.outlook.pst.PstException
import net.thunderbird.library.outlook.pst.PstFile
import net.thunderbird.library.outlook.pst.PstSource

private const val TAG = "OutlookFileReader"
private const val FILE_EXTENSION = ".pst"

/**
 * Opens Outlook files the user has chosen.
 */
internal class OutlookFileReader(
    private val contentResolver: ContentResolver,
    private val logger: Logger,
) {
    /**
     * Makes sure the file can still be opened after the app was restarted. Not all apps providing files support that.
     */
    fun keepAccess(uri: String) = try {
        contentResolver.takePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (e: SecurityException) {
        logger.debug(TAG, e) { "Can't keep access to the file" }
    }

    fun releaseAccess(uri: String) = try {
        contentResolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (e: SecurityException) {
        logger.debug(TAG, e) { "There is no access to the file" }
    }

    /**
     * Returns the name of the file without extension.
     */
    fun getName(uri: String): String? {
        val name = contentResolver.query(uri.toUri(), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        return if (name?.endsWith(FILE_EXTENSION, ignoreCase = true) == true) {
            name.dropLast(FILE_EXTENSION.length)
        } else {
            name
        }
    }

    /**
     * @throws OutlookImportException if the file can't be read.
     */
    fun open(uri: String): PstFile {
        val source = DescriptorPstSource(openDescriptor(uri))
        var isOpened = false
        return try {
            PstFile.open(source).also { isOpened = true }
        } catch (e: PstException.Unsupported) {
            throw OutlookImportException.UnsupportedFile(e)
        } catch (e: PstException) {
            throw OutlookImportException.InvalidFile(e)
        } finally {
            if (!isOpened) source.close()
        }
    }

    private fun openDescriptor(uri: String): ParcelFileDescriptor {
        val result = runCatching { contentResolver.openFileDescriptor(uri.toUri(), "r") }
        val descriptor = result.getOrNull() ?: throw OutlookImportException.FileUnavailable(result.exceptionOrNull())

        // Files that are downloaded while reading them don't have a size.
        if (descriptor.statSize < 0) {
            descriptor.close()
            throw OutlookImportException.FileNotOnDevice(cause = null)
        }
        return descriptor
    }

    /**
     * Problems with reading the file are not reported as [IOException], because that is also used if the file is
     * damaged, or if saving messages fails.
     */
    private class DescriptorPstSource(private val descriptor: ParcelFileDescriptor) : PstSource {
        private val inputStream = FileInputStream(descriptor.fileDescriptor)
        private val source = FileChannelPstSource(inputStream.channel)

        override val size: Long = source.size

        override fun read(position: Long, buffer: ByteArray, length: Int): Int = try {
            source.read(position, buffer, length)
        } catch (e: IOException) {
            throw OutlookImportException.FileUnavailable(e)
        }

        override fun close() {
            inputStream.close()
            descriptor.close()
        }
    }
}
