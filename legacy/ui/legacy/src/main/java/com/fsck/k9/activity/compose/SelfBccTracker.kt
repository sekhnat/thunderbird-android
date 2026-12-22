package com.fsck.k9.activity.compose

import com.fsck.k9.mail.Address

/**
 * Decides when the sender's own address is added to or removed from the Bcc field of a message.
 *
 * Only an address added by this class is ever removed again. When the user removes that address, the choice is
 * respected for the rest of the message, even if the identity or account changes.
 */
internal class SelfBccTracker {
    private var addedAddress: Address? = null
    private var isAddingAddress = false

    /**
     * When `true`, the Bcc field is left alone, because the user removed the address or the message is a saved draft.
     */
    private var isStopped = false

    val state: State
        get() = State(addedAddress = addedAddress?.address, isStopped = isStopped)

    /**
     * @param selfAddress The address of the current identity, or `null` if the account doesn't use this feature.
     * @param bccAddresses The addresses currently in the Bcc field.
     * @param alwaysBccAddresses The addresses the "Bcc all messages to" setting takes care of.
     */
    fun update(selfAddress: Address?, bccAddresses: List<Address>, alwaysBccAddresses: List<Address>): Change {
        detectRemovalByUser(bccAddresses)

        val previousAddress = addedAddress
        return when {
            isStopped -> Change.NONE
            selfAddress != null && selfAddress.isSameAs(previousAddress) -> Change.NONE
            else -> {
                val otherAddresses = bccAddresses.filterNot { it.isSameAs(previousAddress) } + alwaysBccAddresses
                val addressToAdd = selfAddress?.takeUnless { address -> otherAddresses.any { it.isSameAs(address) } }

                addedAddress = addressToAdd
                isAddingAddress = addressToAdd != null
                Change(addressToRemove = previousAddress, addressToAdd = addressToAdd)
            }
        }
    }

    /**
     * Must be called before [address] is put into the Bcc field, which happens asynchronously.
     *
     * @return `false` if the address is no longer wanted and must not be added.
     */
    fun onAddressReady(address: Address): Boolean {
        val isWanted = isAddingAddress && address.isSameAs(addedAddress)
        if (isWanted) {
            isAddingAddress = false
        }
        return isWanted
    }

    fun stop() {
        isStopped = true
        addedAddress = null
        isAddingAddress = false
    }

    fun restore(state: State) {
        addedAddress = state.addedAddress?.let { Address(it) }
        isStopped = state.isStopped
        isAddingAddress = false
    }

    private fun detectRemovalByUser(bccAddresses: List<Address>) {
        val address = addedAddress ?: return
        if (!isAddingAddress && bccAddresses.none { it.isSameAs(address) }) {
            stop()
        }
    }

    private fun Address.isSameAs(other: Address?): Boolean {
        return other != null && address.equals(other.address, ignoreCase = true)
    }

    data class State(val addedAddress: String?, val isStopped: Boolean)

    data class Change(val addressToRemove: Address?, val addressToAdd: Address?) {
        companion object {
            val NONE = Change(addressToRemove = null, addressToAdd = null)
        }
    }
}
