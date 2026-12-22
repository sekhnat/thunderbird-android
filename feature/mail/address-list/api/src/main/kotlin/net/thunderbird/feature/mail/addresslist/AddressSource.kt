package net.thunderbird.feature.mail.addresslist

import net.thunderbird.feature.account.AccountId

/**
 * Provides the addresses of the messages on this device.
 */
interface AddressSource {
    fun getAccountIds(): List<AccountId>

    /**
     * The addresses of the user.
     */
    fun getOwnAddresses(): Set<String>

    /**
     * Reads messages in the order they were added. Drafts, spam and deleted messages are not included.
     *
     * @param afterMessageId Only messages with a higher ID are returned.
     */
    fun readMessages(accountId: AccountId, afterMessageId: Long, maxCount: Int): List<MessageAddresses>
}

data class MessageAddresses(
    val messageId: Long,
    val date: Long,
    val senders: List<KnownAddress>,
    val replyTo: List<KnownAddress>,
    val recipients: List<KnownAddress>,
)
