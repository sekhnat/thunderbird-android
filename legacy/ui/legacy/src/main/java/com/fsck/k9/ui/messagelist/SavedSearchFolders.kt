package com.fsck.k9.ui.messagelist

import net.thunderbird.components.core.outcome.fold
import net.thunderbird.feature.mail.folder.api.FolderServerId
import net.thunderbird.feature.mail.folder.api.data.repository.FolderQueryRepository
import net.thunderbird.feature.search.legacy.saved.SavedSearchFolder

/**
 * Converts between the folder of a search and the folder of a saved search.
 */
class SavedSearchFolders(
    private val folderQueryRepository: FolderQueryRepository,
) {
    /**
     * Returns `null` if the folder doesn't exist.
     */
    internal suspend fun toSavedSearchFolder(folder: SearchFolder): SavedSearchFolder? {
        return folderQueryRepository.findFolderServerIdById(folder.accountId, folder.folderId)
            .fold(onSuccess = { it }, onFailure = { null })
            ?.let { SavedSearchFolder(folder.accountId, it.serverId) }
    }

    /**
     * Returns `null` if the folder doesn't exist anymore.
     */
    internal suspend fun toSearchFolder(folder: SavedSearchFolder): SearchFolder? {
        return folderQueryRepository.findIdByServerId(folder.accountId, FolderServerId(folder.folderServerId))
            .fold(onSuccess = { it }, onFailure = { null })
            ?.let { SearchFolder(folder.accountId, it) }
    }
}
