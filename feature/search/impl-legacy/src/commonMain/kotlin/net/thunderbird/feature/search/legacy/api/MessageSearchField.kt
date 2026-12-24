package net.thunderbird.feature.search.legacy.api

import kotlinx.serialization.Serializable

/**
 * Represents a field that can be searched in messages.
 * Each enum value corresponds to a specific message attribute that can be used in search queries.
 *
 * @property fieldName The name of the database column associated with this search field.
 * @property fieldType The type of the search field, which determines how it can be queried.
 * @property customQueryTemplate An optional custom query template for fields that require special handling.
 */
@Serializable
enum class MessageSearchField(
    override val fieldName: String,
    override val fieldType: SearchFieldType,
    override val customQueryTemplate: String? = null,
) : SearchField {
    CC("cc_list", SearchFieldType.TEXT),
    DATE("date", SearchFieldType.NUMBER),
    FLAG("flags", SearchFieldType.TEXT),
    ID("id", SearchFieldType.NUMBER),
    SENDER("sender_list", SearchFieldType.TEXT),
    SUBJECT("subject", SearchFieldType.TEXT),
    UID("uid", SearchFieldType.TEXT),
    TO("to_list", SearchFieldType.TEXT),
    FOLDER("folder_id", SearchFieldType.NUMBER),
    BCC("bcc_list", SearchFieldType.TEXT),
    REPLY_TO("reply_to_list", SearchFieldType.TEXT),
    MESSAGE_CONTENTS(
        fieldName = "message_contents",
        fieldType = SearchFieldType.CUSTOM,
        customQueryTemplate = "messages.id IN (SELECT docid FROM messages_fulltext WHERE body MATCH ?)",
    ),

    /** What a user typed. It can be anywhere in a message, see [SqlWhereClause.Builder]. */
    ANY_TEXT("any_text", SearchFieldType.CUSTOM),

    /** Like [ANY_TEXT], but only in one part of a message. */
    TEXT_IN_SUBJECT("text_in_subject", SearchFieldType.CUSTOM),
    TEXT_IN_SENDER("text_in_sender", SearchFieldType.CUSTOM),

    /** This includes Cc and Bcc. */
    TEXT_IN_RECIPIENTS("text_in_recipients", SearchFieldType.CUSTOM),
    TEXT_IN_BODY("text_in_body", SearchFieldType.CUSTOM),
    TEXT_IN_ATTACHMENT_NAMES("text_in_attachment_names", SearchFieldType.CUSTOM),
    ATTACHMENT_COUNT("attachment_count", SearchFieldType.NUMBER),

    /** The size of all parts. Parts that weren't downloaded count with the size the server reported. */
    SIZE(
        fieldName = "(SELECT SUM(decoded_body_size) FROM message_parts WHERE root = messages.message_part_id)",
        fieldType = SearchFieldType.NUMBER,
    ),
    DELETED("deleted", SearchFieldType.NUMBER),
    THREAD_ID("threads.root", SearchFieldType.NUMBER),
    INTEGRATE("integrate", SearchFieldType.NUMBER),
    NEW_MESSAGE("new_message", SearchFieldType.NUMBER),
    READ("read", SearchFieldType.NUMBER),
    FLAGGED("flagged", SearchFieldType.NUMBER),
    VISIBLE("visible", SearchFieldType.NUMBER),
    ;

    /** Whether the value is what a user typed, so it can contain several words and phrases. */
    val isUserText: Boolean
        get() = when (this) {
            ANY_TEXT,
            TEXT_IN_SUBJECT,
            TEXT_IN_SENDER,
            TEXT_IN_RECIPIENTS,
            TEXT_IN_BODY,
            TEXT_IN_ATTACHMENT_NAMES,
            -> true

            else -> false
        }
}
