package net.thunderbird.feature.mail.download

import kotlinx.serialization.Serializable
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Provides access to messages whose content was only downloaded partially.
 */
interface MessageCompletionSource {
    /**
     * Returns the messages of all folders the user synchronizes, except for spam and trash. The newest one comes first.
     */
    suspend fun getIncompleteMessages(accountId: AccountId): List<IncompleteMessage>

    /**
     * Downloads the missing content.
     *
     * @throws MailDownloadException if there is a problem with the connection or the folder.
     */
    suspend fun completeMessages(accountId: AccountId, messages: MessagesInFolder, listener: CompletionListener)

    /**
     * The available storage space in bytes.
     */
    fun getFreeSpace(): Long

    data class MessagesInFolder(val folderId: FolderId, val messageServerIds: List<String>)

    interface CompletionListener {
        /**
         * Called before a message is downloaded.
         *
         * @return `false` to stop. This message and the remaining ones are not downloaded then.
         */
        fun onBeforeMessage(messageServerId: String): Boolean

        /**
         * Called if a message couldn't be retrieved, read or saved.
         */
        fun onMessageFailed(messageServerId: String)
    }
}

@Serializable
data class IncompleteMessage(
    val folderId: FolderId,
    val messageServerId: String,
)
