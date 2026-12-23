package com.fsck.k9.storage.messages

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.fsck.k9.mail.Address
import com.fsck.k9.storage.RobolectricTest
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.search.legacy.LocalMessageSearch
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.api.SearchAttribute
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause
import org.junit.After
import org.junit.Test

/**
 * Tests what a user finds, from the text they typed to the messages.
 */
class SearchMessagesTest : RobolectricTest() {
    private val database = createDatabase()
    private val folderId = database.createFolder()
    private val testSubject =
        RetrieveMessageListOperations(createLockableDatabaseMock(database), AccountIdFactory.create())

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `should find the beginning of words everywhere`() {
        // Arrange
        createMessage("subject", subject = "Your Invoice")
        createMessage("sender", from = "Invoice Office <office@domain.example>")
        createMessage("to", to = "invoices@domain.example")
        createMessage("cc", cc = "Invoice <cc@domain.example>")
        createMessage("bcc", bcc = "Invoice <bcc@domain.example>")
        createMessage("text", text = "the invoice is attached")
        createMessage("attachment", attachment = "2024_invoice.pdf")
        createMessage("other", subject = "Hello", text = "voice")

        // Act
        val result = search("invo")

        // Assert
        assertThat(result).containsExactly("attachment", "bcc", "cc", "sender", "subject", "text", "to")
    }

    @Test
    fun `should ignore upper case and accents`() {
        createMessage("1", subject = "M\u00FCller")
        createMessage("2", text = "CAF\u00C9")

        assertThat(search("MULLER")).containsExactly("1")
        assertThat(search("m\u00FCller")).containsExactly("1")
        assertThat(search("cafe")).containsExactly("2")
    }

    @Test
    fun `should find words in different places`() {
        createMessage("1", from = "Anna <a@domain.example>", subject = "invoice")
        createMessage("2", from = "Anna <a@domain.example>", text = "invoice")
        createMessage("3", from = "Anna <a@domain.example>", attachment = "invoice.pdf")
        createMessage("4", from = "Anna <a@domain.example>", subject = "Hello")
        createMessage("5", from = "Ben <b@domain.example>", subject = "invoice")

        assertThat(search("anna invoice")).containsExactly("1", "2", "3")
        assertThat(search("invoice anna")).containsExactly("1", "2", "3")
    }

    @Test
    fun `should find exact phrases`() {
        createMessage("1", text = "the annual report is ready")
        createMessage("2", text = "report the annual numbers")
        createMessage("3", text = "annual reports")

        assertThat(search("\"annual report\"")).containsExactly("1")
        assertThat(search("annual report")).containsExactly("1", "2", "3")
    }

    @Test
    fun `should find email addresses`() {
        createMessage("1", from = "anna.b@domain.example")
        createMessage("2", from = "b.anna@domain.example")

        assertThat(search("anna.b@domain.example")).containsExactly("1")
        assertThat(search("anna.b@dom")).containsExactly("1")
        assertThat(search("domain.example")).containsExactly("1", "2")
    }

    @Test
    fun `should not fail for any input`() {
        createMessage("1", subject = "a OR b")
        val queries = listOf("\"", "\"\"", "(", ")", "a OR", "OR", "AND b", "NOT", "a NEAR/3", "*", "^", "'") +
            listOf("%", "_", "\\", ";--", "a:", "subject:a", "-", "", " ", "\u0000", "a\u0000b", "?", "\"a\"b\"") +
            listOf("\u0301", "\uD83D\uDE00", "\uD83D")

        queries.forEach { query ->
            search(query)
            searchWordParts(query)
        }

        assertThat(search("a OR")).containsExactly("1")
        assertThat(search("\"OR")).containsExactly("1")
    }

    @Test
    fun `should find parts of words in the subject and addresses with the slower search`() {
        createMessage("1", subject = "Invoice")
        createMessage("2", from = "invoices@domain.example")
        createMessage("3", text = "invoice")
        createMessage("4", subject = "100% off")
        createMessage("5", subject = "100 off")

        assertThat(search("voice")).isEmpty()
        assertThat(searchWordParts("voice")).containsExactly("1", "2")
        assertThat(searchWordParts("voice domain")).containsExactly("2")
        assertThat(searchWordParts("%")).containsExactly("4")
    }

    @Test
    fun `should find messages that are not in the index yet`() {
        // Arrange
        createMessage("indexed", from = "Anna <a@domain.example>", text = "invoice")
        createMessage("text", from = "Anna <a@domain.example>", text = "the invoice", isQueued = true)
        createMessage("subject", from = "Anna <a@domain.example>", subject = "invoices", isQueued = true)
        createMessage("part", from = "Anna <a@domain.example>", isQueued = true)
        createMessage("other", from = "Ben <b@domain.example>", text = "invoice", isQueued = true)

        // Act
        val result = search("anna invo")

        // Assert
        assertThat(result).containsExactly("indexed", "subject", "text")
    }

    @Test
    fun `should only search in the selected folder`() {
        createMessage("1", subject = "invoice")
        createMessage("2", subject = "invoice", folderId = database.createFolder())

        assertThat(search("invoice", "folder_id = $folderId")).containsExactly("1")
    }

    @Test
    fun `should not find deleted messages`() {
        createMessage("1", subject = "invoice")
        database.execSQL("UPDATE messages SET deleted = 1")

        assertThat(search("invoice")).isEmpty()
        assertThat(searchWordParts("invoice")).isEmpty()
    }

    @Suppress("LongParameterList")
    private fun createMessage(
        uid: String,
        from: String = "",
        to: String = "",
        cc: String = "",
        bcc: String = "",
        subject: String = "",
        text: String = "",
        attachment: String? = null,
        isQueued: Boolean = false,
        folderId: Long = this.folderId,
    ) {
        val messagePartId = database.createMessagePart()
        if (attachment != null) {
            database.createMessagePart(seq = 1, root = messagePartId.toInt(), displayName = attachment)
        }
        val messageId = database.createMessage(
            folderId,
            uid = uid,
            subject = subject,
            senderList = Address.pack(Address.parse(from)),
            toList = Address.pack(Address.parse(to)),
            ccList = Address.pack(Address.parse(cc)),
            bccList = Address.pack(Address.parse(bcc)),
            messagePartId = messagePartId,
        )
        database.createThread(messageId)
        if (isQueued) {
            database.addToSearchIndexQueue(messageId, text)
        } else {
            SearchIndexEntryOperations().createOrReplaceEntry(database, messageId, text)
        }
    }

    private fun search(query: String, folderSelection: String = "1") = runQuery(query, folderSelection) { this }

    private fun searchWordParts(query: String) = runQuery(query) { matchWordParts() }

    private fun runQuery(
        query: String,
        folderSelection: String = "1",
        configure: SqlWhereClause.Builder.() -> SqlWhereClause.Builder,
    ): List<String> {
        val search = LocalMessageSearch().apply {
            and(MessageSearchField.ANY_TEXT, query, SearchAttribute.CONTAINS)
        }
        val whereClause = SqlWhereClause.Builder().withConditions(search.conditions).configure().build()
        return testSubject.getMessages<String>(
            selection = "(${whereClause.selection}) AND $folderSelection",
            selectionArgs = whereClause.selectionArgs.toTypedArray(),
            sortOrder = "uid",
            mapper = { it.messageServerId },
        )
    }
}
