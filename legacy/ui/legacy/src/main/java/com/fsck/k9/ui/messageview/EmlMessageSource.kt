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

private const val TAG = "EmlMessageSource"

/**
 * Provides the emails that can be exported.
 */
internal interface EmlMessageSource {
    /**
     * @return `null` if the email no longer exists.
     */
    suspend fun getMessage(reference: MessageReference): EmlMessage?
}

/**
 * @property contentUri Provides the content of the `.eml` file.
 */
internal data class EmlMessage(
    val reference: MessageReference,
    val contentUri: Uri,
    val subject: String,
    val date: Instant?,
)

internal class LocalEmlMessageSource(
    private val localStoreProvider: LocalStoreProvider,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : EmlMessageSource {
    override suspend fun getMessage(reference: MessageReference): EmlMessage? = withContext(ioDispatcher) {
        try {
            val localStore = localStoreProvider.getInstance(reference.accountId)
            val folder = localStore.getFolder(reference.folderId).apply { open() }
            folder.getMessage(reference.uid)?.toEmlMessage()
        } catch (e: MessagingException) {
            logger.warn(TAG, e) { "Failed to load an email for the export" }
            null
        }
    }

    private fun LocalMessage.toEmlMessage(): EmlMessage {
        val reference = makeMessageReference()
        return EmlMessage(
            reference = reference,
            contentUri = RawMessageProvider.getRawMessageUri(reference).toKmpUri(),
            subject = subject.orEmpty(),
            date = (sentDate ?: internalDate)?.let { Instant.fromEpochMilliseconds(it.time) },
        )
    }
}
