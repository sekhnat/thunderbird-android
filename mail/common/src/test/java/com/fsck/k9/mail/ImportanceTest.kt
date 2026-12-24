package com.fsck.k9.mail

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.mail.internet.MimeMessage
import kotlin.test.Test

class ImportanceTest {
    @Test
    fun `should read the importance from the headers of common email clients`() {
        val testCases = mapOf(
            listOf("Importance" to "high") to Importance.HIGH,
            listOf("Importance" to " Low ") to Importance.LOW,
            listOf("Importance" to "normal", "X-Priority" to "1") to Importance.NORMAL,
            listOf("Importance" to "unknown", "X-Priority" to "1") to Importance.HIGH,
            listOf("X-Priority" to "1 (Highest)") to Importance.HIGH,
            listOf("X-Priority" to "2") to Importance.HIGH,
            listOf("X-Priority" to "3") to Importance.NORMAL,
            listOf("X-Priority" to "5 (Lowest)") to Importance.LOW,
            listOf("X-Priority" to "") to Importance.NORMAL,
            emptyList<Pair<String, String>>() to Importance.NORMAL,
        )

        for ((headers, expected) in testCases) {
            val message = MimeMessage.create()
            headers.forEach { (name, value) -> message.setHeader(name, value) }

            assertThat(Importance.of(message), name = headers.toString()).isEqualTo(expected)
        }
    }

    @Test
    fun `should be able to read what was added`() {
        for (importance in Importance.entries) {
            val message = MimeMessage.create()

            importance.addTo(message)

            assertThat(Importance.of(message)).isEqualTo(importance)
            assertThat(Importance.fromDatabaseValue(importance.databaseValue)).isEqualTo(importance)
        }
    }

    @Test
    fun `should not add headers to normal messages`() {
        val message = MimeMessage.create()

        Importance.NORMAL.addTo(message)

        assertThat(Importance.HEADERS.flatMap { message.getHeader(it).toList() }).isEmpty()
    }
}
