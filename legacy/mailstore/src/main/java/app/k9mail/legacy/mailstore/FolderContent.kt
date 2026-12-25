package app.k9mail.legacy.mailstore

import net.thunderbird.feature.mail.folder.FolderId

/**
 * @property size The size of the texts and attachments in bytes, without their encoding.
 */
data class FolderContent(val folderId: FolderId, val messageCount: Int, val size: Long)
