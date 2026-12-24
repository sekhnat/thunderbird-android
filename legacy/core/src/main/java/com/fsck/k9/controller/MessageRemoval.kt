package com.fsck.k9.controller

import app.k9mail.legacy.message.controller.MessageReference
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * A request of the user that makes messages disappear from the folder they are in.
 *
 * @property isThreads Whether each message stands for all messages of its conversation.
 */
sealed interface MessageRemoval {
    val messages: List<MessageReference>
    val isThreads: Boolean

    data class Delete(
        override val messages: List<MessageReference>,
        override val isThreads: Boolean,
    ) : MessageRemoval

    data class Archive(
        override val messages: List<MessageReference>,
        override val isThreads: Boolean,
    ) : MessageRemoval

    data class Move(
        override val messages: List<MessageReference>,
        override val isThreads: Boolean,
        val destinationFolderIds: Map<AccountId, FolderId>,
        val isSpam: Boolean = false,
    ) : MessageRemoval
}
