package net.thunderbird.feature.search.legacy.sql

import net.thunderbird.feature.search.legacy.api.MessageSearchField

private const val LIKE_EXPRESSION = "LIKE ? ESCAPE '\\'"
private const val NO_MATCH = "0"

/**
 * Finds the messages that contain all words of a query in a [field] that [MessageSearchField.isUserText].
 *
 * With [MessageSearchField.ANY_TEXT], each word can be in the subject, the names and addresses, the text, or the names
 * of the attachments.
 */
internal class UserTextClause(field: MessageSearchField, private val query: String) {
    private val scope = Scope.of(field)
    private val terms = SearchTerms.parse(query).terms

    /**
     * Messages from before the search index was changed are added to it in the background. Until this is done for a
     * message, it's listed in `fulltext_queue`, and its text is only in the old index.
     */
    fun appendIndexCondition(sql: StringBuilder, arguments: MutableList<String>) {
        if (terms.isEmpty()) {
            sql.append(NO_MATCH)
            return
        }

        // The name of a column in the query itself has no effect on quoted text. So it has to be on the left side.
        sql.append("messages.id IN (SELECT docid FROM messages_fulltext WHERE ${scope.indexColumn} MATCH ?")
        arguments.add(terms.joinToString(" ") { it.fulltextExpression })

        sql.append(" UNION ALL SELECT queue.message_id FROM fulltext_queue queue")
        sql.append(" JOIN messages queued ON (queued.id = queue.message_id) WHERE queue.is_missing = 1")
        for (term in terms) {
            sql.append(" AND (")
            appendTableConditions(sql, arguments, tableName = "queued", term.text)
            if (scope.isInOldIndex) {
                if (scope.isInTables) sql.append(" OR ")
                sql.append("queue.message_id IN")
                sql.append(" (SELECT docid FROM messages_fulltext_old WHERE messages_fulltext_old MATCH ?)")
                arguments.add(term.fulltextExpression)
            }
            sql.append(")")
        }
        sql.append(")")
    }

    fun appendWordPartsCondition(sql: StringBuilder, arguments: MutableList<String>) {
        if (!scope.isInTables) {
            sql.append(NO_MATCH)
            return
        }

        val texts = terms.map { it.text }.ifEmpty { listOf(query.trim()) }
        texts.forEachIndexed { index, text ->
            if (index > 0) sql.append(" AND ")
            sql.append("(")
            appendTableConditions(sql, arguments, tableName = "messages", text)
            sql.append(")")
        }
    }

    private fun appendTableConditions(
        sql: StringBuilder,
        arguments: MutableList<String>,
        tableName: String,
        text: String,
    ) {
        val conditions = scope.messageColumns.map { column -> "$tableName.$column $LIKE_EXPRESSION" } +
            if (scope.isSearchingAttachments) listOf(attachmentCondition(tableName)) else emptyList()
        conditions.joinTo(sql, separator = " OR ")
        repeat(conditions.size) { arguments.add(text.toLikePattern()) }
    }

    private fun attachmentCondition(tableName: String): String {
        return "$tableName.message_part_id IN (SELECT root FROM message_parts WHERE display_name $LIKE_EXPRESSION" +
            " AND display_name <> 'noname' AND display_name NOT LIKE 'noname.%')"
    }

    private fun String.toLikePattern(): String {
        val escapedText = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return "%$escapedText%"
    }

    /**
     * @property indexColumn What to search in the search index: one of its columns, or the table name for all of them.
     * @property messageColumns The columns of the message table with the same content.
     * @property isSearchingAttachments Whether to look for names of attachments in the table of message parts.
     * @property isInOldIndex Whether the old index has the content.
     */
    private enum class Scope(
        val indexColumn: String,
        val messageColumns: List<String> = emptyList(),
        val isSearchingAttachments: Boolean = false,
        val isInOldIndex: Boolean = false,
    ) {
        EVERYTHING(
            indexColumn = "messages_fulltext",
            messageColumns = listOf("subject", "sender_list", "to_list", "cc_list", "bcc_list"),
            isInOldIndex = true,
        ),
        SUBJECT("messages_fulltext.subject", messageColumns = listOf("subject")),
        SENDER("messages_fulltext.senders", messageColumns = listOf("sender_list")),
        RECIPIENTS("messages_fulltext.recipients", messageColumns = listOf("to_list", "cc_list", "bcc_list")),
        BODY("messages_fulltext.body", isInOldIndex = true),
        ATTACHMENTS("messages_fulltext.attachments", isSearchingAttachments = true),
        ;

        val isInTables: Boolean
            get() = messageColumns.isNotEmpty() || isSearchingAttachments

        companion object {
            fun of(field: MessageSearchField): Scope = when (field) {
                MessageSearchField.ANY_TEXT -> EVERYTHING
                MessageSearchField.TEXT_IN_SUBJECT -> SUBJECT
                MessageSearchField.TEXT_IN_SENDER -> SENDER
                MessageSearchField.TEXT_IN_RECIPIENTS -> RECIPIENTS
                MessageSearchField.TEXT_IN_BODY -> BODY
                MessageSearchField.TEXT_IN_ATTACHMENT_NAMES -> ATTACHMENTS
                else -> error("Not a field for text from the user: $field")
            }
        }
    }
}
