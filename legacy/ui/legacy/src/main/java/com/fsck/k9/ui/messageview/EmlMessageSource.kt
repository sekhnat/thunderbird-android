package com.fsck.k9.ui.messageview

import app.k9mail.legacy.message.controller.MessageReference
import com.eygraber.uri.Uri
import com.eygraber.uri.toKmpUri
import com.fsck.k9.mailstore.LocalMessage
import com.fsck.k9.mailstore.LocalStoreProvider
import com.fsck.k9.provider.RawMessageProvider
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.mail.message.list.LocalMessageUidPrefixProvider

private const val TAG = "EmlMessageSource"

/**
 * Provides the emails that can be exported.
 */
internal interface EmlMessageSource {
    /**
     * @param isThread Whether to return all emails of the conversation in this folder.
     * @return An empty list if the email no longer exists.
     */
    suspend fun getMessages(reference: MessageReference, isThread: Boolean): List<EmlMessage>
}

/**
 * @property contentUri Provides the content of the `.eml` file.
 * @property isIncomplete Whether some parts of the email are only on the server.
 */
internal data class EmlMessage(
    val reference: MessageReference,
    val contentUri: Uri,
    val subject: String,
    val date: Instant?,
    val isIncomplete: Boolean,
)

internal class LocalEmlMessageSource(
    private val localStoreProvider: LocalStoreProvider,
    private val localMessageUidPrefixProvider: LocalMessageUidPrefixProvider,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : EmlMessageSource {
    override suspend fun getMessages(
        reference: MessageReference,
        isThread: Boolean,
    ): List<EmlMessage> = withContext(ioDispatcher) {
        try {
            val localStore = localStoreProvider.getInstance(reference.accountId)
            val folder = localStore.getFolder(reference.folderId).apply { open() }
            val message = folder.getMessage(reference.uid)
            when {
                message == null -> emptyList()
                isThread -> localStore.getMessagesInThread(message.threadRootId).map { it.toEmlMessage() }
                else -> listOf(message.toEmlMessage())
            }
        } catch (e: MessagingException) {
            logger.warn(TAG, e) { "Failed to load an email for the export" }
            emptyList()
        }
    }

    private val LocalMessage.threadRootId: Long
        get() = if (rootId == -1L) threadId else rootId

    private fun LocalMessage.toEmlMessage(): EmlMessage {
        val reference = makeMessageReference()
        val isOnServer = !reference.uid.startsWith(localMessageUidPrefixProvider.get())
        return EmlMessage(
            reference = reference,
            contentUri = RawMessageProvider.getRawMessageUri(reference).toKmpUri(),
            subject = subject.orEmpty(),
            date = (sentDate ?: internalDate)?.let { Instant.fromEpochMilliseconds(it.time) },
            isIncomplete = isOnServer && !isSet(Flag.X_DOWNLOADED_FULL),
        )
    }
}
