package net.thunderbird.feature.mail.addresslist

import kotlinx.coroutines.flow.Flow
import net.thunderbird.feature.account.AccountId

/**
 * A list of all email addresses found in messages on this device. It only leaves the device when the user exports it.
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
     * Finds all addresses, in the same order as [search].
     *
     * @param query A part of the address or name, or an empty string for all addresses.
     * @param includeAutomated Whether to include addresses that usually don't accept messages, like `no-reply@`.
     */
    suspend fun getAddresses(query: String, includeAutomated: Boolean): List<KnownAddress>

    /**
     * Forgets an address. It isn't collected again until the whole list is cleared.
     */
    suspend fun remove(address: String)

    /**
     * Sets whether addresses are collected and suggested.
     */
    suspend fun setEnabled(isEnabled: Boolean)

    /**
     * Forgets all addresses, including the ones that were removed. From now on, only addresses of newer messages are
     * added.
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
