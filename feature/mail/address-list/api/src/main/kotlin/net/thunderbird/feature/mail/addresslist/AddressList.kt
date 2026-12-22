package net.thunderbird.feature.mail.addresslist

import kotlinx.coroutines.flow.Flow
import net.thunderbird.feature.account.AccountId

/**
 * A list of all email addresses found in messages on this device. It never leaves the device.
 */
interface AddressList {
    val state: Flow<AddressListState>

    /**
     * Finds addresses by a part of the address or name, starting with the ones that are most likely wanted. Addresses
     * of all accounts are included.
     *
     * This must not be called on the main thread.
     */
    fun search(query: String, maxResults: Int): List<KnownAddress>

    /**
     * Sets whether addresses are collected and suggested.
     */
    suspend fun setEnabled(isEnabled: Boolean)

    /**
     * Forgets all addresses. From now on, only addresses of newer messages are added.
     */
    suspend fun clear()

    /**
     * Collects the addresses of all messages again.
     */
    suspend fun rebuild()

    /**
     * Adds the addresses of messages that were added since the last update.
     *
     * @param isComplete Whether to look at all messages. This also finds the ones that were only downloaded partially
     *   before.
     */
    suspend fun update(accountId: AccountId, isComplete: Boolean = false)

    /**
     * Updates all accounts, and looks at all messages from time to time.
     */
    suspend fun updateAll()

    suspend fun removeAccount(accountId: AccountId)
}

data class AddressListState(
    val isEnabled: Boolean,
    val addressCount: Int,
    val isUpdating: Boolean = false,
)
