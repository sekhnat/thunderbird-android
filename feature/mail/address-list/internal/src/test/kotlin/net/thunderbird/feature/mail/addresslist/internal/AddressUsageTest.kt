package net.thunderbird.feature.mail.addresslist.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import kotlin.test.Test

class AddressUsageTest {
    @Test
    fun `should recognize automated senders`() {
        listOf("no-reply", "noreply", "No_Reply", "do-not-reply", "MAILER-DAEMON", "orders.noreply", "noreply+abc")
            .forEach { assertThat(createUsage(it).isAutomated, it).isTrue() }
    }

    @Test
    fun `should not treat people as automated senders`() {
        listOf("bob", "reply", "noreen", "bouncer.bob", "alice.postmasters").forEach {
            assertThat(createUsage(it).isAutomated, it).isEqualTo(false)
        }
    }

    private fun createUsage(localPart: String) = AddressUsage("$localPart@domain.example", name = null)
}
