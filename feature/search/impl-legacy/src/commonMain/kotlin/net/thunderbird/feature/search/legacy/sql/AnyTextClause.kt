package net.thunderbird.feature.search.legacy.sql

private const val LIKE_EXPRESSION = "LIKE ? ESCAPE '\\'"

/**
 * Finds the messages that contain all words of a query. Each word can be in the subject, the names and addresses, the
 * text, or the names of the attachments.
 */
internal class AnyTextClause(private val query: String) {
    private val terms = SearchTerms.parse(query).terms

    /**
     * Messages from before the search index was changed are added to it in the background. Until this is done for a
     * message, it's listed in `fulltext_queue`, and its text is only in the old index.
     */
    fun appendIndexCondition(sql: StringBuilder, arguments: MutableList<String>) {
        if (terms.isEmpty()) {
            sql.append("0")
            return
        }

        sql.append("messages.id IN (SELECT docid FROM messages_fulltext WHERE messages_fulltext MATCH ?")
        arguments.add(terms.joinToString(" ") { it.fulltextExpression })

        sql.append(" UNION ALL SELECT queue.message_id FROM fulltext_queue queue")
        sql.append(" JOIN messages queued ON (queued.id = queue.message_id) WHERE queue.is_missing = 1")
        for (term in terms) {
            sql.append(" AND (")
            appendColumnConditions(sql, arguments, tableName = "queued", term.text)
            sql.append(" OR queue.message_id IN")
            sql.append(" (SELECT docid FROM messages_fulltext_old WHERE messages_fulltext_old MATCH ?))")
            arguments.add(term.fulltextExpression)
        }
        sql.append(")")
    }

    fun appendWordPartsCondition(sql: StringBuilder, arguments: MutableList<String>) {
        val texts = terms.map { it.text }.ifEmpty { listOf(query.trim()) }
        texts.forEachIndexed { index, text ->
            if (index > 0) sql.append(" AND ")
            sql.append("(")
            appendColumnConditions(sql, arguments, tableName = "messages", text)
            sql.append(")")
        }
    }

    private fun appendColumnConditions(
        sql: StringBuilder,
        arguments: MutableList<String>,
        tableName: String,
        text: String,
    ) {
        COLUMNS.joinTo(sql, separator = " OR ") { column -> "$tableName.$column $LIKE_EXPRESSION" }
        repeat(COLUMNS.size) { arguments.add(text.toLikePattern()) }
    }

    private fun String.toLikePattern(): String {
        val escapedText = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return "%$escapedText%"
    }

    private companion object {
        val COLUMNS = listOf("subject", "sender_list", "to_list", "cc_list", "bcc_list")
    }
}
