package com.fsck.k9.controller

import app.k9mail.legacy.message.controller.MessageReference
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Finds all messages of a sender in a folder, so they can be removed at the same time.
 */
interface MessageSweeper {
    /**
     * @param senderAddress The email address. Only messages from exactly this address are found.
     */
    suspend fun findMessages(accountId: AccountId, folderId: FolderId, senderAddress: String): SweepableMessages
}

/**
 * @property messages The messages on this device, from the newest to the oldest.
 * @property isMovable Whether messages of the account can be moved to another folder.
 * @property isDeletedPermanently Whether deleted messages of the folder don't go to the Trash folder.
 */
data class SweepableMessages(
    val messages: List<SweepableMessage>,
    val isMovable: Boolean,
    val isDeletedPermanently: Boolean,
)

/**
 * @property isMovable `false` if the message isn't on the server yet.
 */
data class SweepableMessage(
    val reference: MessageReference,
    val date: Instant,
    val isMovable: Boolean,
)

/**
 * Which messages of a sender to remove.
 */
enum class SweepRange {
    ALL,
    ALL_BUT_NEWEST,
    OLDER_THAN_10_DAYS,
    ;

    /**
     * @param messages The messages from the newest to the oldest.
     */
    fun select(messages: List<SweepableMessage>, now: Instant): List<SweepableMessage> = when (this) {
        ALL -> messages
        ALL_BUT_NEWEST -> messages.drop(1)
        OLDER_THAN_10_DAYS -> messages.filter { it.date < now - MINIMUM_AGE }
    }

    private companion object {
        val MINIMUM_AGE = 10.days
    }
}
