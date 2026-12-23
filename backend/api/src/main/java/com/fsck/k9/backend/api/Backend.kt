package com.fsck.k9.backend.api

import com.fsck.k9.mail.BodyFactory
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Part
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.mail.folder.api.FolderPathDelimiter

interface Backend {
    val supportsFlags: Boolean
    val supportsExpunge: Boolean
    val supportsMove: Boolean
    val supportsCopy: Boolean
    val supportsUpload: Boolean
    val supportsTrashFolder: Boolean
    val supportsSearchByDate: Boolean
    val supportsFolderSubscriptions: Boolean
    val isPushCapable: Boolean

    /** Whether [getServerFolderSummary] and [downloadAllMessages] can be used. */
    val supportsDownloadingAllMessages: Boolean get() = false

    /** Whether [completeMessages] can be used. */
    val supportsCompletingMessages: Boolean get() = false

    /** Whether messages can be downloaded while the account is synchronized. */
    val supportsParallelConnections: Boolean get() = false

    @Throws(MessagingException::class)
    fun refreshFolderList(): FolderPathDelimiter?

    // TODO: Add a way to cancel the sync process
    fun sync(folderServerId: String, syncConfig: SyncConfig, listener: SyncListener)

    @Throws(MessagingException::class)
    fun downloadMessage(syncConfig: SyncConfig, folderServerId: String, messageServerId: String)

    @Throws(MessagingException::class)
    fun downloadMessageStructure(folderServerId: String, messageServerId: String)

    @Throws(MessagingException::class)
    suspend fun downloadCompleteMessage(folderServerId: String, messageServerId: String)

    /**
     * Retrieves how many messages there are in a folder on the server, and how large they are.
     */
    @Throws(MessagingException::class)
    suspend fun getServerFolderSummary(folderServerId: String): ServerFolderSummary {
        throw UnsupportedOperationException("not implemented")
    }

    /**
     * Downloads all messages of a folder including their attachments. Messages that are present are skipped.
     */
    @Throws(MessagingException::class)
    suspend fun downloadAllMessages(folderServerId: String, listener: MessageDownloadListener) {
        throw UnsupportedOperationException("not implemented")
    }

    /**
     * Downloads the missing content of messages that are present, including their attachments.
     *
     * An exception means that there is a problem with the connection or the folder, not with a single message.
     */
    @Throws(MessagingException::class)
    suspend fun completeMessages(
        folderServerId: String,
        messageServerIds: List<String>,
        listener: MessageCompletionListener,
    ) {
        throw UnsupportedOperationException("not implemented")
    }

    @Throws(MessagingException::class)
    fun setFlag(folderServerId: String, messageServerIds: List<String>, flag: Flag, newState: Boolean)

    @Throws(MessagingException::class)
    fun markAllAsRead(folderServerId: String)

    @Throws(MessagingException::class)
    fun expunge(folderServerId: String)

    @Throws(MessagingException::class)
    fun deleteMessages(folderServerId: String, messageServerIds: List<String>)

    /**
     * Deletes drafts that were replaced or sent.
     *
     * Unlike [deleteMessages], this doesn't keep them on the server until the folder is expunged, if the server
     * supports that.
     */
    @Throws(MessagingException::class)
    fun deleteDrafts(folderServerId: String, messageServerIds: List<String>) {
        deleteMessages(folderServerId, messageServerIds)
    }

    @Throws(MessagingException::class)
    fun deleteAllMessages(folderServerId: String)

    @Throws(MessagingException::class)
    fun moveMessages(
        sourceFolderServerId: String,
        targetFolderServerId: String,
        messageServerIds: List<String>,
    ): Map<String, String>?

    @Throws(MessagingException::class)
    fun moveMessagesAndMarkAsRead(
        sourceFolderServerId: String,
        targetFolderServerId: String,
        messageServerIds: List<String>,
    ): Map<String, String>?

    @Throws(MessagingException::class)
    fun copyMessages(
        sourceFolderServerId: String,
        targetFolderServerId: String,
        messageServerIds: List<String>,
    ): Map<String, String>?

    @Throws(MessagingException::class)
    fun search(
        folderServerId: String,
        query: String?,
        requiredFlags: Set<Flag>?,
        forbiddenFlags: Set<Flag>?,
        performFullTextSearch: Boolean,
    ): List<String>

    @Throws(MessagingException::class)
    fun fetchPart(folderServerId: String, messageServerId: String, part: Part, bodyFactory: BodyFactory)

    @Throws(MessagingException::class)
    fun findByMessageId(folderServerId: String, messageId: String): String?

    @Throws(MessagingException::class)
    fun uploadMessage(folderServerId: String, message: Message): String?

    @Throws(MessagingException::class)
    fun sendMessage(message: Message)

    fun createPusher(callback: BackendPusherCallback): BackendPusher
}
