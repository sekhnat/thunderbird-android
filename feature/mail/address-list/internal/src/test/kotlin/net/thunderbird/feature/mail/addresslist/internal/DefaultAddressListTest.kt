package net.thunderbird.feature.mail.addresslist.internal

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.addresslist.AddressListState
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.MessageAddresses
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val OWN_ADDRESS = "me@domain.example"

@RunWith(RobolectricTestRunner::class)
class DefaultAddressListTest {
    private val database = AddressDatabase(RuntimeEnvironment.getApplication(), name = null)
    private val source = FakeAddressSource(ownAddresses = setOf(OWN_ADDRESS))
    private var now = Instant.fromEpochMilliseconds(100.hours.inWholeMilliseconds)
    private val testSubject = DefaultAddressList(
        database = database,
        source = source,
        clock = object : Clock {
            override fun now() = now
        },
        ioDispatcher = UnconfinedTestDispatcher(),
    )

    @AfterTest
    fun tearDown() = database.close()

    @Test
    fun `should find people by parts of their name and address`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, KnownAddress("emile.durand@domain.example", "Émile Durand")),
            received(2, KnownAddress("bob@durand.example")),
        )

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(search("emile")).containsExactly("emile.durand@domain.example")
        assertThat(search("ÉMI")).containsExactly("emile.durand@domain.example")
        assertThat(search("durand em")).containsExactly("emile.durand@domain.example")
        assertThat(search("bob@")).containsExactly("bob@durand.example")
        assertThat(search("alice")).isEmpty()
        assertThat(search(" ")).isEmpty()
    }

    @Test
    fun `should treat special characters like other text`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, KnownAddress("a_b@domain.example")),
            received(2, KnownAddress("acb@domain.example")),
        )

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(search("a_b")).containsExactly("a_b@domain.example")
        assertThat(search("%")).isEmpty()
        assertThat(search("\\")).isEmpty()
        assertThat(search("' OR 1=1 --")).isEmpty()
    }

    @Test
    fun `should list people the user has written to first and automated senders last`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, KnownAddress("no-reply@x.example")),
            received(2, KnownAddress("no-reply@x.example")),
            received(3, KnownAddress("sender@x.example")),
            received(4, KnownAddress("sender@x.example")),
            received(5, KnownAddress("rare@x.example")),
            sent(6, KnownAddress("friend@x.example")),
        )

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(search("x.example"))
            .containsExactly("friend@x.example", "sender@x.example", "rare@x.example", "no-reply@x.example")
    }

    @Test
    fun `should list an address once with its latest name`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("Bob@x.example", "Old name"), date = 1000))
        source.messages[ACCOUNT_2] = listOf(received(1, KnownAddress("bob@x.example", "New name"), date = 2000))

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(testSubject.search("bob", maxResults = 10))
            .containsExactly(KnownAddress("bob@x.example", "New name"))
        assertThat(testSubject.state.first()).isEqualTo(AddressListState(isEnabled = true, addressCount = 1))
    }

    @Test
    fun `should ignore own and unusable addresses`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, KnownAddress("ME@domain.example")),
            received(2, KnownAddress("undisclosed-recipients:;")),
            received(3, KnownAddress("ünicode@domain.example")),
            received(4, KnownAddress("@domain.example")),
        )

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(testSubject.state.first().addressCount).isEqualTo(0)
    }

    @Test
    fun `should only read new messages and all messages once a day`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("a@x.example")))
        testSubject.updateAll()
        source.messages[ACCOUNT_1] = source.messages.getValue(ACCOUNT_1) + received(2, KnownAddress("b@x.example"))

        // Act
        testSubject.update(ACCOUNT_1)
        now += 25.hours
        testSubject.update(ACCOUNT_1)

        // Assert
        assertThat(source.firstReadMessageIds).containsExactly(0L, 1L, 0L)
        assertThat(database.search(listOf("x.example"), maxResults = 10).size).isEqualTo(2)
    }

    @Test
    fun `should read more messages than fit in one batch`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = List(1200) { received(it + 1L, KnownAddress("user$it@x.example")) }

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(testSubject.state.first().addressCount).isEqualTo(1200)
        assertThat(database.getLastMessageId(ACCOUNT_1)).isEqualTo(1200)
    }

    @Test
    fun `should keep addresses of messages that were removed`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("a@x.example")))
        testSubject.updateAll()
        source.messages[ACCOUNT_1] = emptyList()

        // Act
        testSubject.update(ACCOUNT_1, isComplete = true)

        // Assert
        assertThat(search("a@")).containsExactly("a@x.example")
    }

    @Test
    fun `should only add newer messages after clearing the list until it is rebuilt`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("old@x.example")))
        testSubject.updateAll()

        // Act & Assert
        testSubject.clear()
        source.messages[ACCOUNT_1] = source.messages.getValue(ACCOUNT_1) +
            received(2, KnownAddress("new@x.example"), date = now.toEpochMilliseconds() + 1)
        testSubject.update(ACCOUNT_1, isComplete = true)
        assertThat(search("x.example")).containsExactly("new@x.example")

        testSubject.rebuild()
        assertThat(testSubject.state.first().addressCount).isEqualTo(2)
    }

    @Test
    fun `should list all addresses with or without automated senders`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, KnownAddress("no-reply@shop.example")),
            received(2, KnownAddress("alice@domain.example")),
            received(3, KnownAddress("bob@domain.example")),
            received(4, KnownAddress("bob@domain.example")),
        )

        // Act
        testSubject.updateAll()

        // Assert
        assertThat(testSubject.getAddresses("", includeAutomated = false).map { it.address })
            .containsExactly("bob@domain.example", "alice@domain.example")
        assertThat(testSubject.getAddresses("", includeAutomated = true).map { it.address })
            .containsExactly("bob@domain.example", "alice@domain.example", "no-reply@shop.example")
        assertThat(testSubject.getAddresses("ali", includeAutomated = true).map { it.address })
            .containsExactly("alice@domain.example")
    }

    @Test
    fun `should not suggest a removed address until the list is cleared`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(
            received(1, KnownAddress("alice@domain.example")),
            received(2, KnownAddress("bob@domain.example")),
        )
        testSubject.updateAll()

        // Act
        testSubject.remove("ALICE@domain.example")
        val resultAfterRemoving = search("domain")
        val countAfterRemoving = testSubject.state.first().addressCount
        testSubject.rebuild()
        val resultAfterRebuilding = search("domain")
        testSubject.clear()
        testSubject.rebuild()

        // Assert
        assertThat(resultAfterRemoving).containsExactly("bob@domain.example")
        assertThat(countAfterRemoving).isEqualTo(1)
        assertThat(resultAfterRebuilding).containsExactly("bob@domain.example")
        assertThat(search("alice")).containsExactly("alice@domain.example")
    }

    @Test
    fun `should neither collect nor suggest addresses while disabled`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("a@x.example")))
        testSubject.updateAll()

        // Act & Assert
        testSubject.setEnabled(false)
        source.messages[ACCOUNT_1] = source.messages.getValue(ACCOUNT_1) + received(2, KnownAddress("b@x.example"))
        testSubject.update(ACCOUNT_1)
        assertThat(search("x.example")).isEmpty()
        assertThat(testSubject.state.first()).isEqualTo(AddressListState(isEnabled = false, addressCount = 1))

        testSubject.setEnabled(true)
        assertThat(testSubject.state.first()).isEqualTo(AddressListState(isEnabled = true, addressCount = 2))
    }

    @Test
    fun `should forget the addresses of a removed account`() = runTest {
        // Arrange
        source.messages[ACCOUNT_1] = listOf(received(1, KnownAddress("a@x.example")))
        source.messages[ACCOUNT_2] = listOf(received(1, KnownAddress("b@x.example")))
        testSubject.updateAll()

        // Act
        testSubject.removeAccount(ACCOUNT_1)

        // Assert
        assertThat(search("x.example")).containsExactly("b@x.example")
    }

    private fun search(query: String) = testSubject.search(query, maxResults = 10).map { it.address }

    private fun received(id: Long, sender: KnownAddress, date: Long = id) = MessageAddresses(
        messageId = id,
        date = date,
        senders = listOf(sender),
        replyTo = emptyList(),
        recipients = listOf(KnownAddress(OWN_ADDRESS)),
    )

    private fun sent(id: Long, recipient: KnownAddress) = MessageAddresses(
        messageId = id,
        date = id,
        senders = listOf(KnownAddress(OWN_ADDRESS)),
        replyTo = emptyList(),
        recipients = listOf(recipient),
    )

    private companion object {
        val ACCOUNT_1 = AccountIdFactory.create()
        val ACCOUNT_2 = AccountIdFactory.create()
    }
}
