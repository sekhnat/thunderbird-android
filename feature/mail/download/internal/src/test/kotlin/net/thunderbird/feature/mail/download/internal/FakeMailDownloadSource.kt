package net.thunderbird.feature.mail.download.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.DownloadableFolders
import net.thunderbird.feature.mail.download.FolderDownloadListener
import net.thunderbird.feature.mail.download.FolderSize
import net.thunderbird.feature.mail.download.MailDownloadSource
import net.thunderbird.feature.mail.folder.FolderId

internal class FakeMailDownloadSource(
    private val folders: List<DownloadableFolders.Folder> = emptyList(),
    private val sizes: Map<FolderId, FolderSize> = emptyMap(),
) : MailDownloadSource {
    val downloadedFolderIds = mutableListOf<FolderId>()
    var freeBytes = Long.MAX_VALUE
    var onDownload: suspend (FolderId, FolderDownloadListener) -> Unit = { _, _ -> }
    var onGetFolderSize: () -> Unit = {}

    override suspend fun getFolders(accountId: AccountId) =
        DownloadableFolders(folders, hasFolderWithAllMessages = false)

    override suspend fun getFolderSize(accountId: AccountId, folderId: FolderId): FolderSize {
        onGetFolderSize()
        return sizes.getValue(folderId)
    }

    override suspend fun downloadFolder(accountId: AccountId, folderId: FolderId, listener: FolderDownloadListener) {
        downloadedFolderIds += folderId
        onDownload(folderId, listener)
    }

    override fun getFreeSpace(): Long = freeBytes
}
