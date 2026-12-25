package net.thunderbird.feature.mail.messagefile.internal

import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.messagefile.MessageFile
import net.thunderbird.feature.mail.messagefile.MessageFileError
import net.thunderbird.feature.mail.messagefile.MessageFileSource

internal class FakeMessageFileSource(
    private val accounts: List<MessageFileSource.Account>,
) : MessageFileSource {
    var result: Outcome<MessageFile, MessageFileError> = Outcome.Success(MessageFile("id", isEncrypted = false))
    var uploadFolders = emptySet<FolderId>()
    var isCopySuccessful = true
    var beforeOpen: suspend () -> Unit = {}
    val copies = mutableListOf<Triple<MessageFile, AccountId, FolderId>>()
    val openedUris = mutableListOf<String>()
    val closedFiles = mutableListOf<MessageFile>()

    override suspend fun open(uri: String): Outcome<MessageFile, MessageFileError> {
        beforeOpen()
        openedUris += uri
        return result
    }

    override fun close(file: MessageFile) {
        closedFiles += file
    }

    override suspend fun getAccounts() = accounts

    override suspend fun isUploadNeeded(accountId: AccountId, folderId: FolderId) = folderId in uploadFolders

    override suspend fun copyToFolder(file: MessageFile, accountId: AccountId, folderId: FolderId): Boolean {
        copies += Triple(file, accountId, folderId)
        return isCopySuccessful
    }
}
