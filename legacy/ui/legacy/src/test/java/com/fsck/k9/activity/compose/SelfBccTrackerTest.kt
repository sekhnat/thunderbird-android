package com.fsck.k9.activity.compose

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.activity.compose.SelfBccTracker.Change
import com.fsck.k9.mail.Address
import org.junit.Test

class SelfBccTrackerTest {
    private val testSubject = SelfBccTracker()

    @Test
    fun `should add the address of the current identity`() {
        // Act
        val result = update(ALICE)

        // Assert
        assertThat(result).isEqualTo(Change(addressToRemove = null, addressToAdd = ALICE))
    }

    @Test
    fun `should do nothing when the account does not use the feature`() {
        // Act
        val result = update(selfAddress = null)

        // Assert
        assertThat(result).isEqualTo(Change.NONE)
    }

    @Test
    fun `should replace the address when the identity changes`() {
        // Arrange
        addToBcc(ALICE)

        // Act
        val result = update(BOB, bccAddresses = listOf(ALICE, OTHER))

        // Assert
        assertThat(result).isEqualTo(Change(addressToRemove = ALICE, addressToAdd = BOB))
    }

    @Test
    fun `should remove the address when switching to an account that does not use the feature`() {
        // Arrange
        addToBcc(ALICE)

        // Act
        val result = update(selfAddress = null, bccAddresses = listOf(ALICE))

        // Assert
        assertThat(result).isEqualTo(Change(addressToRemove = ALICE, addressToAdd = null))
    }

    @Test
    fun `should not change anything when the address stays the same`() {
        // Arrange
        addToBcc(ALICE)

        // Act
        val result = update(Address("ALICE@domain.example"), bccAddresses = listOf(ALICE))

        // Assert
        assertThat(result).isEqualTo(Change.NONE)
    }

    @Test
    fun `should not add an address that is already in the Bcc field`() {
        // Act
        val result = update(ALICE, bccAddresses = listOf(Address("Alice@domain.example", "Alice")))

        // Assert
        assertThat(result).isEqualTo(Change.NONE)
    }

    @Test
    fun `should not remove an address the user entered`() {
        // Arrange
        update(ALICE, bccAddresses = listOf(ALICE))

        // Act
        val result = update(BOB, bccAddresses = listOf(ALICE))

        // Assert
        assertThat(result).isEqualTo(Change(addressToRemove = null, addressToAdd = BOB))
    }

    @Test
    fun `should not add an address covered by the always Bcc setting`() {
        // Act
        val result = update(ALICE, alwaysBccAddresses = listOf(ALICE))

        // Assert
        assertThat(result).isEqualTo(Change.NONE)
    }

    @Test
    fun `should not add an address again after the user removed it`() {
        // Arrange
        addToBcc(ALICE)

        // Act
        val identityChange = update(BOB, bccAddresses = emptyList())
        val nextIdentityChange = update(ALICE, bccAddresses = emptyList())

        // Assert
        assertThat(identityChange).isEqualTo(Change.NONE)
        assertThat(nextIdentityChange).isEqualTo(Change.NONE)
    }

    @Test
    fun `should not mistake an address that is still being added for a removed one`() {
        // Arrange
        update(ALICE)

        // Act
        val result = update(BOB, bccAddresses = emptyList())

        // Assert
        assertThat(result).isEqualTo(Change(addressToRemove = ALICE, addressToAdd = BOB))
    }

    @Test
    fun `should reject an outdated address`() {
        // Arrange
        update(ALICE)
        update(BOB)

        // Act
        val isAliceWanted = testSubject.onAddressReady(ALICE)
        val isBobWanted = testSubject.onAddressReady(BOB)

        // Assert
        assertThat(isAliceWanted).isFalse()
        assertThat(isBobWanted).isTrue()
    }

    @Test
    fun `should leave drafts alone`() {
        // Arrange
        testSubject.stop()

        // Act
        val result = update(ALICE)

        // Assert
        assertThat(result).isEqualTo(Change.NONE)
    }

    @Test
    fun `should keep tracking the address after restoring the state`() {
        // Arrange
        addToBcc(ALICE)
        val restoredTestSubject = SelfBccTracker()

        // Act
        restoredTestSubject.restore(testSubject.state)
        val result = restoredTestSubject.update(BOB, bccAddresses = listOf(ALICE), alwaysBccAddresses = emptyList())

        // Assert
        assertThat(result).isEqualTo(Change(addressToRemove = ALICE, addressToAdd = BOB))
    }

    private fun addToBcc(address: Address) {
        update(address)
        testSubject.onAddressReady(address)
    }

    private fun update(
        selfAddress: Address?,
        bccAddresses: List<Address> = emptyList(),
        alwaysBccAddresses: List<Address> = emptyList(),
    ) = testSubject.update(selfAddress, bccAddresses, alwaysBccAddresses)

    private companion object {
        val ALICE = Address("alice@domain.example")
        val BOB = Address("bob@domain.example")
        val OTHER = Address("other@domain.example")
    }
}
