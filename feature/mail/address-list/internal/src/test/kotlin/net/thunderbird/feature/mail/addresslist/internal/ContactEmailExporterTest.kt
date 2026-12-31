package net.thunderbird.feature.mail.addresslist.internal

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsOnly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.MessageAddresses
import org.junit.Rule
import org.junit.rules.TemporaryFolder

private const val OWN_ADDRESS = "me@domain.example"
private val ACCOUNT_1 = AccountIdFactory.create()
private val ACCOUNT_2 = AccountIdFactory.create()
private val ALICE = KnownAddress("alice@domain.example")
private val BOB = KnownAddress("bob@domain.example")

class ContactEmailExporterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val source = FakeAddressSource(ownAddresses = setOf(OWN_ADDRESS))
    private val progress = mutableListOf<AddressExportProgress>()
    private val testSubject by lazy { ContactEmailExporter(source, temporaryFolder.root) }

    @Test
    fun `should export the latest email of each person from all accounts`() {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, ALICE, day = 3), received(2, ALICE, day = 1))
        source.messages[ACCOUNT_2] = listOf(received(3, ALICE, day = 2), received(4, BOB, day = 1))

        // Act
        val files = export(ALICE, BOB)

        // Assert
        assertThat(files).containsOnly(
            "alice@domain.example.eml" to "message 1",
            "bob@domain.example.eml" to "message 4",
        )
        assertThat(progress).containsExactly(AddressExportProgress(0, 2), AddressExportProgress(1, 2))
    }

    @Test
    fun `should ignore other people and emails that were only sent to a person`() {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, ALICE, day = 1),
            received(2, KnownAddress(OWN_ADDRESS), day = 2, recipient = BOB),
            received(3, KnownAddress("removed@domain.example"), day = 3),
        )

        // Act
        val files = export(ALICE, BOB)

        // Assert
        assertThat(files).containsOnly("alice@domain.example.eml" to "message 1")
    }

    @Test
    fun `should ignore the case of addresses`() {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("ALICE@Domain.example"), day = 1))

        // Act + Assert
        assertThat(export(KnownAddress("Alice@domain.example")))
            .containsOnly("alice@domain.example.eml" to "message 1")
    }

    @Test
    fun `should prefer an email without attachments that is not much older`() {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, ALICE, day = 0),
            received(2, ALICE, day = 1),
            received(3, ALICE, day = 366, hasAttachments = true),
            received(4, BOB, day = 0),
            received(5, BOB, day = 366, hasAttachments = true),
        )

        // Act
        val files = export(ALICE, BOB)

        // Assert
        assertThat(files).containsOnly(
            "alice@domain.example.eml" to "message 2",
            "bob@domain.example.eml" to "message 5",
        )
    }

    @Test
    fun `should look at all messages`() {
        // Arrange
        source.messages[ACCOUNT_1] = (1L..1200L).map { received(it, ALICE, day = it) }

        // Act + Assert
        assertThat(export(ALICE)).containsOnly("alice@domain.example.eml" to "message 1200")
    }

    @Test
    fun `should leave out emails that can't be read`() {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, ALICE, day = 1), received(2, BOB, day = 1))
        source.damagedMessageIds += 1L

        // Act + Assert
        assertThat(export(ALICE, BOB)).containsOnly("bob@domain.example.eml" to "message 2")
    }

    @Test
    fun `should use different names that are safe for files`() {
        // Arrange
        val addresses = listOf("../a@domain.example", "..\\a@domain.example", "\"a:b\"@domain.example")
            .map { KnownAddress(it) }
        source.messages[ACCOUNT_1] = addresses.mapIndexed { index, address -> received(index + 1L, address, day = 1) }

        // Act + Assert
        assertThat(export(*addresses.toTypedArray())).containsOnly(
            "_._a@domain.example.eml" to "message 1",
            "_._a@domain.example (2).eml" to "message 2",
            "_a_b_@domain.example.eml" to "message 3",
        )
    }

    @Test
    fun `should create an empty archive if there are no emails`() {
        assertThat(export(ALICE)).isEmpty()
        assertThat(progress).isEmpty()
    }

    private fun export(vararg addresses: KnownAddress): Map<String, String> {
        val outputStream = ByteArrayOutputStream()
        val count = testSubject.export(addresses.toList(), outputStream, progress::add)

        val files = ZipInputStream(ByteArrayInputStream(outputStream.toByteArray())).use { archive ->
            generateSequence { archive.nextEntry }.associate { it.name to archive.readBytes().decodeToString() }
        }
        assertThat(count).isEqualTo(files.size)
        assertThat(temporaryFolder.root.list().orEmpty().toList()).isEmpty()
        return files
    }

    private fun received(
        id: Long,
        sender: KnownAddress,
        day: Long,
        hasAttachments: Boolean = false,
        recipient: KnownAddress = KnownAddress(OWN_ADDRESS),
    ) = MessageAddresses(
        messageId = id,
        date = day.days.inWholeMilliseconds,
        senders = listOf(sender),
        replyTo = emptyList(),
        recipients = listOf(recipient),
        hasAttachments = hasAttachments,
    )
}
