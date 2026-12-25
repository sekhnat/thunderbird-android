package net.thunderbird.feature.mail.messagefile

import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Reads emails from files, and copies them to folders.
 */
interface MessageFileSource {
    suspend fun open(uri: String): Outcome<MessageFile, MessageFileError>

    /**
     * Deletes the temporary files.
     */
    fun close(file: MessageFile)

    /**
     * Returns the accounts a message can be copied to.
     */
    suspend fun getAccounts(): List<Account>

    /**
     * Whether messages that are copied to this folder are uploaded to the mail server.
     */
    suspend fun isUploadNeeded(accountId: AccountId, folderId: FolderId): Boolean

    /**
     * Copies the message, and starts uploading it if that is needed.
     *
     * @return `false` if the message couldn't be saved.
     */
    suspend fun copyToFolder(file: MessageFile, accountId: AccountId, folderId: FolderId): Boolean

    data class Account(val id: AccountId, val name: String)
}
