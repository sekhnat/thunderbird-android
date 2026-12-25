package net.thunderbird.app.common.feature.mail.outlookexport

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import net.thunderbird.feature.mail.outlookexport.OutlookExportException
import net.thunderbird.library.outlook.pst.FileChannelPstTarget
import net.thunderbird.library.outlook.pst.PstTarget

/** Space that is left for other apps. */
private const val MIN_FREE_SPACE = 100L * 1024 * 1024

private val STORAGE_FULL_ERRORS = listOf(OsConstants.ENOSPC, OsConstants.EDQUOT, OsConstants.EFBIG)

/**
 * Writes to a file the user has chosen. The existing contents are replaced.
 *
 * Problems are reported as [OutlookExportException], because [IOException] is also used if a message can't be read.
 *
 * @param checkState Called regularly. The export is stopped by throwing an exception.
 */
internal class OutlookExportFile private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val outputStream: FileOutputStream,
    private val checkState: () -> Unit,
) : PstTarget, Closeable {
    private val channel: FileChannel = outputStream.channel
    private val target = FileChannelPstTarget(channel)

    override fun write(position: Long, buffer: ByteArray, length: Int) {
        checkState()
        translateExceptions {
            val storage = Os.fstatvfs(descriptor.fileDescriptor)
            if (storage.f_bavail * storage.f_frsize < MIN_FREE_SPACE) throw OutlookExportException.StorageFull(null)

            target.write(position, buffer, length)
        }
    }

    /**
     * Makes sure that everything is stored.
     */
    fun finish() = translateExceptions { channel.force(true) }

    override fun close() {
        outputStream.close()
        descriptor.close()
    }

    companion object {
        /**
         * @throws OutlookExportException if the file can't be written, or only from the beginning to the end.
         */
        fun open(contentResolver: ContentResolver, uri: Uri, checkState: () -> Unit): OutlookExportFile {
            val descriptor = translateExceptions { contentResolver.openFileDescriptor(uri, "rwt") }
                ?: throw OutlookExportException.FileUnavailable(null)
            val outputStream = FileOutputStream(descriptor.fileDescriptor)
            val file = OutlookExportFile(descriptor, outputStream, checkState)
            var isUsable = false
            try {
                translateExceptions {
                    Os.lseek(descriptor.fileDescriptor, 0, OsConstants.SEEK_SET)
                    file.channel.truncate(0)
                }
                isUsable = true
            } finally {
                if (!isUsable) file.close()
            }
            return file
        }
    }
}

private inline fun <T> translateExceptions(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw e.toExportException()
} catch (e: ErrnoException) {
    throw e.toExportException()
} catch (e: SecurityException) {
    throw OutlookExportException.FileUnavailable(e)
}

private fun Exception.toExportException(): OutlookExportException {
    val isStorageFull = generateSequence<Throwable>(this) { it.cause }
        .any { it is ErrnoException && it.errno in STORAGE_FULL_ERRORS }
    return if (isStorageFull) {
        OutlookExportException.StorageFull(this)
    } else {
        OutlookExportException.FileUnavailable(this)
    }
}
