package com.fsck.k9.ui.messagelist

import androidx.annotation.StringRes
import com.fsck.k9.ui.R
import net.thunderbird.feature.search.legacy.api.MessageSearchField

/**
 * The parts of a message a user can search in.
 */
internal enum class SearchFieldOption(
    val field: MessageSearchField,
    @get:StringRes val labelResId: Int,
) {
    EVERYTHING(MessageSearchField.ANY_TEXT, R.string.search_field_everything),
    SUBJECT(MessageSearchField.TEXT_IN_SUBJECT, R.string.search_field_subject),
    SENDER(MessageSearchField.TEXT_IN_SENDER, R.string.search_field_sender),
    RECIPIENTS(MessageSearchField.TEXT_IN_RECIPIENTS, R.string.search_field_recipients),
    BODY(MessageSearchField.TEXT_IN_BODY, R.string.search_field_body),
    ATTACHMENTS(MessageSearchField.TEXT_IN_ATTACHMENT_NAMES, R.string.search_field_attachments),
    ;

    companion object {
        fun of(field: MessageSearchField): SearchFieldOption = entries.firstOrNull { it.field == field } ?: EVERYTHING
    }
}
