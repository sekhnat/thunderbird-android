package net.thunderbird.feature.mail.addresslist.internal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.KnownAddress

internal class FakeAddressList(
    private var addresses: List<KnownAddress>,
    private val automatedAddresses: List<KnownAddress>,
) : AddressList {
    override val state = MutableStateFlow(AddressListState(isEnabled = true, addressCount = addresses.size))

    override suspend fun getAddresses(query: String, includeAutomated: Boolean): List<KnownAddress> {
        return (if (includeAutomated) addresses + automatedAddresses else addresses).filter { query in it.address }
    }

    override suspend fun remove(address: String) {
        addresses = addresses.filter { it.address != address }
        state.update { it.copy(addressCount = addresses.size) }
    }

    override suspend fun setEnabled(isEnabled: Boolean) = state.update { it.copy(isEnabled = isEnabled) }

    override fun search(query: String, maxResults: Int): List<KnownAddress> = error("not needed")
    override suspend fun clear() = error("not needed")
    override suspend fun rebuild() = error("not needed")
    override suspend fun update(accountId: AccountId, isComplete: Boolean) = error("not needed")
    override suspend fun updateAll() = error("not needed")
    override suspend fun removeAccount(accountId: AccountId) = error("not needed")
}
