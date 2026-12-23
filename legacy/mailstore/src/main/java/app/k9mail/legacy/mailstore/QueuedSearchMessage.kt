package app.k9mail.legacy.mailstore

import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.MessageId

/**
 * A message that has to be added to the search index.
 *
 * @property isMissing Whether the message isn't in the index yet. Otherwise, it is replaced.
 */
data class QueuedSearchMessage(
    val messageId: MessageId,
    val folderId: FolderId,
    val messageServerId: String,
    val isMissing: Boolean,
)
