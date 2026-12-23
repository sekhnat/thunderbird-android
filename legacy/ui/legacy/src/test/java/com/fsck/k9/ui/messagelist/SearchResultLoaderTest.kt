package com.fsck.k9.ui.messagelist

import app.k9mail.legacy.message.controller.MessageReference
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.fsck.k9.mail.AuthType
import com.fsck.k9.mail.ConnectionSecurity
import com.fsck.k9.mail.ServerSettings
import kotlin.test.Test
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.SortType
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.account.storage.profile.AvatarDto
import net.thunderbird.feature.account.storage.profile.AvatarTypeDto
import net.thunderbird.feature.account.storage.profile.ProfileDto
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.message.MessageIdFactory
import net.thunderbird.feature.search.legacy.LocalMessageSearch

class SearchResultLoaderTest {
    private val folderId = FolderIdFactory.create()
    private val account1 = createAccount()
    private val account2 = createAccount()
    private val database = FakeDatabase()
    private val testSubject = SearchResultLoader(database::load)

    @Test
    fun `should return all results if they fit on the first page`() {
        database.results = createMessages(account1, 1..10L)

        val result = testSubject.load(createConfig(limit = 10))

        assertThat(result.messageListItems).hasSize(10)
        assertThat(result.hasMore).isFalse()
    }

    @Test
    fun `should merge the pages of several accounts without gaps or duplicates`() {
        // Arrange
        database.results = createMessages(account1, (1..99L step 2)) + createMessages(account2, (2..60L step 2))
        val expected = database.results.sortedByDescending { it.messageDate }

        (1..81).forEach { limit ->
            // Act
            val result = testSubject.load(createConfig(limit))

            // Assert
            assertThat(result.messageListItems).isEqualTo(expected.take(limit))
            assertThat(result.hasMore).isEqualTo(limit < 80)
        }
    }

    @Test
    fun `should return all results without a limit`() {
        database.results = createMessages(account1, 1..300L)

        val result = testSubject.load(createConfig(limit = null))

        assertThat(result.messageListItems).hasSize(300)
        assertThat(result.hasMore).isFalse()
    }

    @Test
    fun `should only load everything if the database can't sort the messages`() {
        // Arrange
        database.results = createMessages(account1, 1..20L)
        val sortOverrides = mapOf(
            database.results.first().messageReference to MessageSortOverride(isRead = false, isStarred = false),
        )

        // Act
        val sortTypesWithPages = SortType.entries.filter { sortType ->
            testSubject.load(createConfig(limit = 10, sortType = sortType)).hasMore
        }
        val sortTypesWithPagesAndOverrides = SortType.entries.filter { sortType ->
            val config = createConfig(limit = 10, sortType = sortType).copy(sortOverrides = sortOverrides)
            testSubject.load(config).hasMore
        }

        // Assert
        assertThat(SortType.entries - sortTypesWithPages.toSet()).containsExactly(SortType.SORT_SENDER)
        assertThat(sortTypesWithPages - sortTypesWithPagesAndOverrides.toSet())
            .isEqualTo(sortTypesWithPages.filter { it == SortType.SORT_UNREAD || it == SortType.SORT_FLAGGED })
    }

    @Test
    fun `should load everything if the active message isn't on the page`() {
        // Arrange
        database.results = createMessages(account1, 1..20L)
        val activeMessage = database.results.first { it.messageDate == 1L }.messageReference

        // Act
        val result = testSubject.load(createConfig(limit = 10, activeMessage = activeMessage))

        // Assert
        assertThat(result.messageListItems).hasSize(20)
        assertThat(result.hasMore).isFalse()
    }

    @Test
    fun `should look for parts of words if nothing was found`() {
        // Arrange
        database.wordPartResults = createMessages(account1, 1..20L)

        // Act
        val result = testSubject.load(createConfig(limit = 10))

        // Assert
        assertThat(result.messageListItems).hasSize(10)
        assertThat(result.hasMore).isTrue()
    }

    @Test
    fun `should not look for parts of words if something was found`() {
        database.results = createMessages(account1, 1..1L)
        database.wordPartResults = createMessages(account1, 2..3L)

        val result = testSubject.load(createConfig(limit = 10))

        assertThat(result.messageListItems.map { it.messageDate }).containsExactly(1L)
    }

    @Test
    fun `should look for parts of words if only the active message is displayed that isn't a result`() {
        // Arrange
        val (message, activeMessage) = createMessages(account1, 1..2L)
        database.wordPartResults = listOf(message)
        database.otherMessages = listOf(activeMessage)

        // Act
        val result = testSubject.load(createConfig(limit = 10, activeMessage = activeMessage.messageReference))

        // Assert
        assertThat(result.messageListItems).containsExactly(activeMessage, message)
    }

    @Test
    fun `should not look for parts of words if the active message is the only result`() {
        // Arrange
        val (activeMessage, otherMessage) = createMessages(account1, 1..2L)
        database.results = listOf(activeMessage)
        database.wordPartResults = listOf(activeMessage, otherMessage)

        // Act
        val result = testSubject.load(createConfig(limit = 10, activeMessage = activeMessage.messageReference))

        // Assert
        assertThat(result.messageListItems).containsExactly(activeMessage)
    }

    @Test
    fun `should return nothing if nothing was found`() {
        assertThat(testSubject.load(createConfig(limit = 10)).messageListItems).isEmpty()
    }

    /**
     * Applies the limit to each account and always includes the active message, like the real one.
     */
    private class FakeDatabase {
        var results: List<MessageListItem> = emptyList()
        var wordPartResults: List<MessageListItem> = emptyList()
        var otherMessages: List<MessageListItem> = emptyList()

        fun load(config: MessageListConfig, isMatchingWordParts: Boolean): List<MessageListItem> {
            val matches = if (isMatchingWordParts) wordPartResults else results
            val activeMessages = (results + wordPartResults + otherMessages)
                .filter { it.messageReference == config.activeMessage }
            return (matches + activeMessages).distinct()
                .sortedByDescending { it.messageDate }
                .groupBy { it.account.id }.values
                .flatMap { messages -> config.limit?.let { messages.take(it) } ?: messages }
                .sortedByDescending { it.messageDate }
        }
    }

    private fun createConfig(
        limit: Int?,
        sortType: SortType = SortType.SORT_DATE,
        activeMessage: MessageReference? = null,
    ) = MessageListConfig(
        search = LocalMessageSearch(),
        showingThreadedList = false,
        sortType = sortType,
        sortAscending = false,
        sortDateAscending = false,
        activeMessage = activeMessage,
        sortOverrides = emptyMap(),
        limit = limit,
    )

    private fun createMessages(account: LegacyAccount, dates: LongProgression) = dates.map { date ->
        MessageListItem(
            account = account,
            subject = "Subject $date",
            threadCount = 0,
            messageDate = date,
            internalDate = date,
            displayName = "Name",
            displayAddress = null,
            displayMessageDateTime = "",
            previewText = "",
            isMessageEncrypted = false,
            isRead = false,
            isStarred = false,
            isAnswered = false,
            isForwarded = false,
            hasAttachments = false,
            uniqueId = date,
            folderId = folderId,
            messageUid = "uid$date",
            messageId = MessageIdFactory.create(),
            threadRoot = date,
            contactColor = -1,
        )
    }

    private fun createAccount(): LegacyAccount {
        val accountId = AccountIdFactory.create()
        val serverSettings = ServerSettings(
            type = "imap",
            host = "irrelevant",
            port = 993,
            connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
            authenticationType = AuthType.PLAIN,
            username = "irrelevant",
            password = "irrelevant",
            clientCertificateAlias = null,
        )
        return LegacyAccount(
            id = accountId,
            name = "irrelevant",
            email = "irrelevant@domain.example",
            profile = ProfileDto(
                id = accountId,
                name = "irrelevant",
                color = 0,
                avatar = AvatarDto(
                    accountId = accountId,
                    avatarType = AvatarTypeDto.MONOGRAM,
                    avatarMonogram = "ab",
                    avatarImageUri = null,
                    avatarIconName = null,
                ),
            ),
            incomingServerSettings = serverSettings,
            outgoingServerSettings = serverSettings,
            identities = emptyList(),
        )
    }
}
