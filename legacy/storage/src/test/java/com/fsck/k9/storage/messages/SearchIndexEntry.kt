package com.fsck.k9.storage.messages

data class SearchIndexEntry(
    val messageId: Long,
    val subject: String? = null,
    val senders: String? = null,
    val recipients: String? = null,
    val body: String? = null,
    val attachments: String? = null,
)
