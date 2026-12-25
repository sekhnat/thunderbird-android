package net.thunderbird.app.common.feature.mail.messagefile

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Must be the same as in the configuration of the content provider for these files. */
private const val DIRECTORY_NAME = "message_file"

private const val MIN_FREE_SPACE = 50L * 1024 * 1024

/**
 * Manages the temporary files of opened messages. They are kept while a message is displayed, unlike the ones of
 * decrypted messages, which are deleted when the screen is turned off.
 */
class MessageFileStorage(
    context: Context,
    private val coroutineScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val cacheDirectory by lazy { context.cacheDir }
    private val rootDirectory by lazy { File(cacheDirectory, DIRECTORY_NAME) }

    /** Only used by this process, so that cleaning up can't delete files that are still used. */
    private val processId = UUID.randomUUID().toString()

    /**
     * Deletes files that are left if the app was stopped while displaying a message.
     */
    fun init() {
        coroutineScope.launch(ioDispatcher) {
            rootDirectory.listFiles { file -> file.name != processId }?.forEach { it.deleteRecursively() }
        }
    }

    /**
     * Creates the directory for a message.
     */
    fun createDirectory(id: String): File {
        return File(File(rootDirectory, processId), id).apply { mkdirs() }
    }

    val isAlmostFull: Boolean get() = cacheDirectory.usableSpace < MIN_FREE_SPACE
}
