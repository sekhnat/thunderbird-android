package com.fsck.k9.storage.messages

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.mail.Address
import com.fsck.k9.storage.RobolectricTest
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory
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
    private val accountId = AccountIdFactory.create()
    private val database = createDatabase()
    private val folderId = database.createFolder()
    private val testSubject =
        RetrieveMessageListOperations(createLockableDatabaseMock(database), accountId)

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
    fun `should only search in the selected field`() {
        // Arrange
        createMessageInEachPlace("invoice")

        // Act
        val results = FIELDS.associateWith { field -> search("invo", field = field) }

        // Assert
        assertThat(results).isEqualTo(RESULTS_PER_FIELD)
    }

    @Test
    fun `should only search in the selected field of messages that are not in the index yet`() {
        // Arrange
        createMessageInEachPlace("invoice", isQueued = true)

        // Act
        val results = FIELDS.associateWith { field -> search("invo", field = field) }

        // Assert
        assertThat(results).isEqualTo(RESULTS_PER_FIELD)
    }

    @Test
    fun `should only find parts of words in the selected field with the slower search`() {
        // Arrange
        createMessageInEachPlace("invoice")

        // Act
        val results = FIELDS.associateWith { field -> searchWordParts("voic", field) }

        // Assert
        assertThat(results).isEqualTo(RESULTS_PER_FIELD + (MessageSearchField.TEXT_IN_BODY to emptyList()))
    }

    @Test
    fun `should find all words and phrases in the selected field`() {
        createMessage("1", subject = "annual report", text = "Hello")
        createMessage("2", subject = "report", text = "annual")
        createMessage("3", subject = "report, annual", text = "annual report")
        createMessage("4", subject = "annual report", isQueued = true)

        assertThat(search("REPORT ann\u00FAal", field = MessageSearchField.TEXT_IN_SUBJECT))
            .containsExactly("1", "3")
        assertThat(search("report annual", field = MessageSearchField.TEXT_IN_SUBJECT))
            .containsExactly("1", "3", "4")
        assertThat(search("\"annual report\"", field = MessageSearchField.TEXT_IN_SUBJECT))
            .containsExactly("1", "4")
        assertThat(search("\"annual report\"", field = MessageSearchField.TEXT_IN_BODY)).containsExactly("3")
    }

    @Test
    fun `should find words in the names of different attachments but not generated names`() {
        createMessage("1", attachment = "annual_report.pdf")
        createMessage("2", attachment = "noname.txt")

        assertThat(search("report annual", field = MessageSearchField.TEXT_IN_ATTACHMENT_NAMES)).containsExactly("1")
        assertThat(searchWordParts("eport nnual", MessageSearchField.TEXT_IN_ATTACHMENT_NAMES)).containsExactly("1")
        assertThat(searchWordParts("name", MessageSearchField.TEXT_IN_ATTACHMENT_NAMES)).isEmpty()
    }

    @Test
    fun `should not fail for any input`() {
        createMessage("1", subject = "a OR b")
        val queries = listOf("\"", "\"\"", "(", ")", "a OR", "OR", "AND b", "NOT", "a NEAR/3", "*", "^", "'") +
            listOf("%", "_", "\\", ";--", "a:", "subject:a", "-", "", " ", "\u0000", "a\u0000b", "?", "\"a\"b\"") +
            listOf("\u0301", "\uD83D\uDE00", "\uD83D")

        queries.forEach { query ->
            (FIELDS + MessageSearchField.ANY_TEXT).forEach { field ->
                search(query, field = field)
                searchWordParts(query, field)
            }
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
    fun `should not find messages in folders that are left out`() {
        // Arrange
        val trashFolderId = database.createFolder()
        val spamFolderId = database.createFolder()
        createMessage("1", subject = "invoice")
        createMessage("2", text = "invoice", isQueued = true)
        createMessage("trash", subject = "invoice", folderId = trashFolderId)
        createMessage("spam", subject = "invoice", folderId = spamFolderId)
        createMessage("queued", subject = "invoice", isQueued = true, folderId = spamFolderId)

        // Act
        val results = listOf(
            search("invoice", leftOutFolderIds = listOf(trashFolderId, spamFolderId)),
            searchWordParts("voic", leftOutFolderIds = listOf(trashFolderId, spamFolderId)),
        )

        // Assert
        assertThat(results).containsExactly(listOf("1", "2"), listOf("1"))
    }

    @Test
    fun `should not find deleted messages`() {
        createMessage("1", subject = "invoice")
        database.execSQL("UPDATE messages SET deleted = 1")

        assertThat(search("invoice")).isEmpty()
        assertThat(searchWordParts("invoice")).isEmpty()
    }

    private fun createMessageInEachPlace(word: String, isQueued: Boolean = false) {
        createMessage("subject", subject = "Your $word", isQueued = isQueued)
        createMessage("sender", from = "$word <office@domain.example>", isQueued = isQueued)
        createMessage("to", to = "$word@domain.example", isQueued = isQueued)
        createMessage("cc", cc = "$word <cc@domain.example>", isQueued = isQueued)
        createMessage("bcc", bcc = "$word <bcc@domain.example>", isQueued = isQueued)
        createMessage("text", text = "the $word is attached", isQueued = isQueued)
        createMessage("attachment", attachment = "$word.pdf", isQueued = isQueued)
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

    private fun search(
        query: String,
        folderSelection: String = "1",
        field: MessageSearchField = MessageSearchField.ANY_TEXT,
        leftOutFolderIds: List<Long> = emptyList(),
    ) = runQuery(query, field, folderSelection, leftOutFolderIds) { this }

    private fun searchWordParts(
        query: String,
        field: MessageSearchField = MessageSearchField.ANY_TEXT,
        leftOutFolderIds: List<Long> = emptyList(),
    ) = runQuery(query, field, leftOutFolderIds = leftOutFolderIds) { matchWordParts() }

    private fun runQuery(
        query: String,
        field: MessageSearchField,
        folderSelection: String = "1",
        leftOutFolderIds: List<Long> = emptyList(),
        configure: SqlWhereClause.Builder.() -> SqlWhereClause.Builder,
    ): List<String> {
        val search = LocalMessageSearch().apply {
            and(field, query, SearchAttribute.CONTAINS)
            leftOutFolderIds.forEach { folderId ->
                and(
                    MessageSearchField.FOLDER,
                    LegacyFolderIdFactory.of(accountId.value, folderId).toString(),
                    SearchAttribute.NOT_EQUALS,
                )
            }
        }
        val whereClause = SqlWhereClause.Builder().withConditions(search.conditions).configure().build()
        return testSubject.getMessages<String>(
            selection = "(${whereClause.selection}) AND $folderSelection",
            selectionArgs = whereClause.selectionArgs.toTypedArray(),
            sortOrder = "uid",
            mapper = { it.messageServerId },
        )
    }

    private companion object {
        val RESULTS_PER_FIELD = mapOf(
            MessageSearchField.TEXT_IN_SUBJECT to listOf("subject"),
            MessageSearchField.TEXT_IN_SENDER to listOf("sender"),
            MessageSearchField.TEXT_IN_RECIPIENTS to listOf("bcc", "cc", "to"),
            MessageSearchField.TEXT_IN_BODY to listOf("text"),
            MessageSearchField.TEXT_IN_ATTACHMENT_NAMES to listOf("attachment"),
        )
        val FIELDS = RESULTS_PER_FIELD.keys
    }
}
