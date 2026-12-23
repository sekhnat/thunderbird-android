package com.fsck.k9.backend.api

/**
 * The messages of a folder on the server.
 *
 * @property estimatedSize The size of all messages in bytes. For large folders, it is based on a part of the messages.
 */
data class ServerFolderSummary(
    val messageCount: Int,
    val estimatedSize: Long,
)

/**
 * Receives the progress of [Backend.downloadAllMessages].
 */
interface MessageDownloadListener {
    /**
     * Called once it is known what has to be downloaded.
     *
     * @param totalCount The number of messages on the server.
     * @param presentCount The number of messages that don't have to be downloaded, because they are already present.
     */
    fun onStarted(totalCount: Int, presentCount: Int)

    /**
     * Called before some messages are downloaded. The download is stopped by throwing an exception.
     */
    fun onBeforeBatch()

    /**
     * Called when a message was processed.
     *
     * @param isSuccessful `false` if the message couldn't be read or saved, and was skipped.
     */
    fun onMessageProcessed(isSuccessful: Boolean)
}

/**
 * Receives the progress of [Backend.completeMessages].
 */
interface MessageCompletionListener {
    /**
     * Called before a message is downloaded.
     *
     * @return `false` to stop. This message and the remaining ones are not downloaded then.
     */
    fun onBeforeMessage(messageServerId: String): Boolean

    /**
     * Called when all of the content was saved.
     */
    fun onMessageCompleted(messageServerId: String)

    /**
     * Called if a message couldn't be retrieved, read or saved.
     */
    fun onMessageFailed(messageServerId: String)
}
