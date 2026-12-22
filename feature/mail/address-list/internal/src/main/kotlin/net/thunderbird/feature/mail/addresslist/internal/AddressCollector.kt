package net.thunderbird.feature.mail.addresslist.internal

import java.util.Locale
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.MessageAddresses

private const val MAX_ADDRESS_LENGTH = 320
private const val MAX_NAME_LENGTH = 200
private const val LAST_CONTROL_CHARACTER = '\u001F'
private const val LAST_ASCII_CHARACTER = '\u007E'

/**
 * Counts how often each address was used.
 */
internal class AddressCollector(ownAddresses: Set<String>) {
    private val ownAddresses = ownAddresses.map { it.toKey() }.toSet()
    private val usages = mutableMapOf<String, AddressUsage>()

    val result: Collection<AddressUsage> get() = usages.values

    fun add(message: MessageAddresses) {
        val isSent = message.senders.any { it.address.toKey() in ownAddresses }
        message.senders.forEach { add(it, message.date, receivedCount = 1) }
        message.replyTo.forEach { add(it, message.date) }
        message.recipients.forEach { add(it, message.date, sentCount = if (isSent) 1 else 0) }
    }

    private fun add(knownAddress: KnownAddress, date: Long, sentCount: Int = 0, receivedCount: Int = 0) {
        val address = knownAddress.address.trim()
        val key = address.toKey()
        if (key in ownAddresses || !isUsable(address)) return

        val name = knownAddress.name?.toDisplayName()?.takeIf { it.toKey() != key }
        val usage = AddressUsage(address, name, sentCount, receivedCount, lastUsed = date)
        usages[key] = usages[key]?.plus(usage) ?: usage
    }

    /**
     * The composer only supports addresses that consist of ASCII characters.
     */
    private fun isUsable(address: String): Boolean {
        return address.length <= MAX_ADDRESS_LENGTH &&
            address.indexOf('@') in 1 until address.lastIndex &&
            address.all { it > ' ' && it <= LAST_ASCII_CHARACTER }
    }

    private fun String.toDisplayName(): String? {
        return filter { it > LAST_CONTROL_CHARACTER }.trim().take(MAX_NAME_LENGTH).ifEmpty { null }
    }

    private fun String.toKey() = lowercase(Locale.ROOT)
}

/**
 * Adds the usage of the same address. The name of the more recent one is used.
 */
internal operator fun AddressUsage.plus(other: AddressUsage): AddressUsage {
    val (older, newer) = if (other.lastUsed >= lastUsed) this to other else other to this
    return newer.copy(
        name = newer.name ?: older.name,
        sentCount = sentCount + other.sentCount,
        receivedCount = receivedCount + other.receivedCount,
    )
}
