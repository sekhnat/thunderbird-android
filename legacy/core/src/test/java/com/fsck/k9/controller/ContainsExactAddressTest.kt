package com.fsck.k9.controller

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.mail.Address
import org.junit.Test

class ContainsExactAddressTest {

    @Test
    fun `should ignore the case`() {
        assertThat(listOf(Address("News@Shop.example", "Shop")).containsExactAddress("news@shop.example")).isTrue()
    }

    @Test
    fun `should not match similar addresses or names`() {
        val addresses = listOf(
            Address("more-news@shop.example"),
            Address("news@shop.example.invalid"),
            Address("other@shop.example", "news@shop.example"),
        )

        assertThat(addresses.containsExactAddress("news@shop.example")).isFalse()
    }
}
