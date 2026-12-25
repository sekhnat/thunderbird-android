package net.thunderbird.app.common.feature.mail.messagefile

import android.net.Uri
import androidx.core.net.toUri
import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.controller.MessagingControllerCommands.PendingAppend
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.Part
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeUtility
import com.fsck.k9.mailstore.MessageViewInfo
import com.fsck.k9.mailstore.MessageViewInfoExtractorFactory
import com.fsck.k9.mailstore.SaveMessageDataCreator
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.reader.api.html.MessageReaderHtmlSettingsProvider
import net.thunderbird.feature.mail.messagefile.MessageFile
import net.thunderbird.feature.mail.messagefile.MessageFileError
import net.thunderbird.feature.mail.messagefile.MessageFileSource

private const val TAG = "MessageFileSource"

private val SMIME_TYPES = listOf("application/pkcs7-mime", "application/x-pkcs7-mime")
private const val SMIME_KIND_PARAMETER = "smime-type"
private const val SMIME_KIND_SIGNED = "signed-data"

/**
 * The contents of a message that is currently displayed.
 */
internal interface OpenedMessages {
    fun getViewInfo(file: MessageFile): MessageViewInfo?
}

@Suppress("LongParameterList")
internal class LegacyMessageFileSource(
    private val fileCopier: MessageFileCopier,
    private val storage: MessageFileStorage,
    private val parser: MessageFileParser,
    private val viewInfoExtractorFactory: MessageViewInfoExtractorFactory,
    private val htmlSettingsProvider: MessageReaderHtmlSettingsProvider,
    private val accountManager: LegacyAccountManager,
    private val messageStoreManager: MessageStoreManager,
    private val saveMessageDataCreator: SaveMessageDataCreator,
    private val messagingController: MessagingController,
    private val coroutineScope: CoroutineScope,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MessageFileSource, OpenedMessages {
    private val openedMessages = ConcurrentHashMap<String, OpenedMessage>()

    override suspend fun open(uri: String): Outcome<MessageFile, MessageFileError> {
        val id = UUID.randomUUID().toString()
        return try {
            withContext(ioDispatcher) { open(uri.toUri(), id) }
        } catch (e: CancellationException) {
            close(id)
            throw e
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun open(uri: Uri, id: String): Outcome<MessageFile, MessageFileError> {
        val directory = storage.createDirectory(id)
        val outcome = try {
            val file = File(directory, "source")
            val error = fileCopier.copy(uri, file)
            if (error == null) Outcome.Success(open(file, directory, id)) else Outcome.Failure(error)
        } catch (_: NotAMessageException) {
            Outcome.Failure(MessageFileError.NOT_A_MESSAGE)
        } catch (e: Exception) {
            // The message can contain personal data.
            logger.warn(TAG) { "Failed to read a message from a file: ${e::class.simpleName}" }
            Outcome.Failure(if (storage.isAlmostFull) MessageFileError.STORAGE_FULL else MessageFileError.DAMAGED)
        }
        if (outcome is Outcome.Failure) directory.deleteRecursively()
        return outcome
    }

    private fun open(file: File, directory: File, id: String): MessageFile {
        val message = parser.parse(file, directory)
        message.setFlag(Flag.X_DOWNLOADED_FULL, true)
        message.setFlag(Flag.SEEN, true)
        message.sentDate?.let { message.internalDate = it }
        val viewInfo = viewInfoExtractorFactory.create(htmlSettingsProvider.create())
            .extractMessageForView(message, null, false)
        openedMessages[id] = OpenedMessage(message, viewInfo, directory)
        return MessageFile(id, isEncrypted = viewInfo.isEncrypted)
    }

    override fun getViewInfo(file: MessageFile): MessageViewInfo? = openedMessages[file.id]?.viewInfo

    override fun close(file: MessageFile) = close(file.id)

    private fun close(id: String) {
        val openedMessage = openedMessages.remove(id)
        coroutineScope.launch(ioDispatcher) {
            if (openedMessage == null) {
                storage.createDirectory(id).deleteRecursively()
            } else {
                // The message might still be copied.
                openedMessage.mutex.withLock { openedMessage.directory.deleteRecursively() }
            }
        }
    }

    override suspend fun getAccounts(): List<MessageFileSource.Account> {
        return accountManager.findAll().map { MessageFileSource.Account(it.id, it.name ?: it.email) }
    }

    override suspend fun isUploadNeeded(accountId: AccountId, folderId: FolderId): Boolean = withContext(ioDispatcher) {
        messagingController.supportsUpload(accountId) &&
            messageStoreManager.getMessageStore(accountId).getFolder(folderId, FolderDetailsAccessor::isLocalOnly) ==
            false
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun copyToFolder(file: MessageFile, accountId: AccountId, folderId: FolderId): Boolean {
        val openedMessage = openedMessages[file.id] ?: return false
        return withContext(NonCancellable + ioDispatcher) {
            openedMessage.mutex.withLock {
                try {
                    copyToFolder(openedMessage.message, accountId, folderId)
                    true
                } catch (e: Exception) {
                    logger.error(TAG, e) { "Failed to copy a message to a folder" }
                    false
                }
            }
        }
    }

    private suspend fun copyToFolder(message: MimeMessage, accountId: AccountId, folderId: FolderId) {
        val messageStore = messageStoreManager.getMessageStore(accountId)
        val messageData = saveMessageDataCreator.createSaveMessageData(message, MessageDownloadState.FULL)
        val messageId = messageStore.saveLocalMessage(folderId, messageData)

        if (isUploadNeeded(accountId, folderId)) {
            val messageServerId = checkNotNull(messageStore.getMessageServerId(messageId))
            messagingController.queuePendingCommand(accountId, PendingAppend.create(folderId, messageServerId))
            messagingController.processPendingCommands(accountId)
        }
    }

    /**
     * Only OpenPGP is supported when displaying messages. With S/MIME, the whole content is a single attachment.
     */
    private val MessageViewInfo.isEncrypted: Boolean
        get() = cryptoResultAnnotation != null || attachments.orEmpty().singleOrNull()?.part?.isSmimeEncrypted == true

    private val Part.isSmimeEncrypted: Boolean
        get() = SMIME_TYPES.any { MimeUtility.isSameMimeType(mimeType, it) } &&
            !MimeUtility.getHeaderParameter(
                contentType,
                SMIME_KIND_PARAMETER,
            ).equals(SMIME_KIND_SIGNED, ignoreCase = true)

    private class OpenedMessage(val message: MimeMessage, val viewInfo: MessageViewInfo, val directory: File) {
        val mutex = Mutex()
    }
}
