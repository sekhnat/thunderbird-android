package net.thunderbird.feature.mail.addresslist.internal

import java.io.OutputStream
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressSource
import net.thunderbird.feature.mail.addresslist.MessageAddresses

internal class FakeAddressSource(private val ownAddresses: Set<String>) : AddressSource {
    val messages = mutableMapOf<AccountId, List<MessageAddresses>>()
    val firstReadMessageIds = mutableListOf<Long>()
    val damagedMessageIds = mutableSetOf<Long>()

    override fun getAccountIds(): List<AccountId> = messages.keys.toList()

    override fun getOwnAddresses(): Set<String> = ownAddresses

    override fun readMessages(accountId: AccountId, afterMessageId: Long, maxCount: Int): List<MessageAddresses> {
        firstReadMessageIds += afterMessageId
        return messages[accountId].orEmpty().filter { it.messageId > afterMessageId }.take(maxCount)
    }

    override fun writeMessage(accountId: AccountId, messageId: Long, outputStream: OutputStream): Boolean {
        outputStream.write("message $messageId".encodeToByteArray())
        return messageId !in damagedMessageIds
    }
}
