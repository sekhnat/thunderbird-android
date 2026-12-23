package app.k9mail.legacy.mailstore

import net.thunderbird.feature.mail.folder.FolderId

/**
 * A message whose content was only downloaded partially, or not at all.
 */
data class IncompleteMessage(
    val folderId: FolderId,
    val messageServerId: String,
)
