package net.thunderbird.feature.mail.addresslist.internal.ui

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.RecipientField
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserContract.Event

@OptIn(ExperimentalCoroutinesApi::class)
class AddressBrowserViewModelTest {
    private val alice = KnownAddress("alice@domain.example", "Alice")
    private val bob = KnownAddress("bob@domain.example")
    private val shop = KnownAddress("no-reply@shop.example")
    private val addressList = FakeAddressList(listOf(alice, bob), automatedAddresses = listOf(shop))
    private val testSubject by lazy { AddressBrowserViewModel(addressList) }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should list the addresses that match`() {
        // Act
        val allAddresses = testSubject.state.value.addresses
        testSubject.event(Event.OnShowAutomatedChange(true))
        val addressesWithAutomated = testSubject.state.value.addresses
        testSubject.event(Event.OnQueryChange("bob"))

        // Assert
        assertThat(allAddresses.orEmpty()).containsExactly(alice, bob)
        assertThat(addressesWithAutomated.orEmpty()).containsExactly(alice, bob, shop)
        assertThat(testSubject.state.value.addresses.orEmpty()).containsExactly(bob)
    }

    @Test
    fun `should keep the selection in the order it was made while searching`() {
        // Act
        testSubject.event(Event.OnAddressToggle(bob))
        testSubject.event(Event.OnQueryChange("alice"))
        testSubject.event(Event.OnAddressToggle(alice))
        testSubject.event(Event.OnAddressToggle(bob))
        testSubject.event(Event.OnAddressToggle(bob))

        // Assert
        assertThat(testSubject.state.value.selectedAddresses).containsExactly(alice, bob)
    }

    @Test
    fun `should start with an empty selection and the suggested field`() {
        // Arrange
        testSubject.event(Event.OnAddressToggle(bob))
        testSubject.event(Event.OnQueryChange("bob"))

        // Act
        testSubject.event(Event.OnOpen(RecipientField.CC))

        // Assert
        assertThat(testSubject.state.value.selectedAddresses).isEmpty()
        assertThat(testSubject.state.value.query).isEmpty()
        assertThat(testSubject.state.value.field).isEqualTo(RecipientField.CC)
    }

    @Test
    fun `should only remove an address after asking`() {
        // Arrange
        testSubject.event(Event.OnAddressToggle(bob))
        testSubject.event(Event.OnRemoveClick(alice))
        testSubject.event(Event.OnRemoveDismissed)
        val addressesAfterDismissing = testSubject.state.value.addresses

        // Act
        testSubject.event(Event.OnRemoveClick(bob))
        testSubject.event(Event.OnRemoveConfirmed)

        // Assert
        assertThat(addressesAfterDismissing.orEmpty()).containsExactly(alice, bob)
        assertThat(testSubject.state.value.addresses.orEmpty()).containsExactly(alice)
        assertThat(testSubject.state.value.selectedAddresses).isEmpty()
        assertThat(testSubject.state.value.addressToRemove).isNull()
    }

    @Test
    fun `should turn on the suggestions`() {
        // Arrange
        addressList.state.update { it.copy(isEnabled = false) }

        // Act
        testSubject.event(Event.OnEnableClick)

        // Assert
        assertThat(testSubject.state.value.addressList?.isEnabled == true).isTrue()
    }
}

private class FakeAddressList(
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
