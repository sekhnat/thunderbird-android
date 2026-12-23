package net.thunderbird.app.common.feature.mail.outlookimport

import android.content.Context
import android.database.SQLException
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mailstore.SaveMessageDataCreator
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.list.LocalMessageUidPrefixProvider
import net.thunderbird.feature.mail.outlookimport.ImportedFile
import net.thunderbird.feature.mail.outlookimport.OutlookFile
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImportException
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener.Result
import net.thunderbird.feature.mail.outlookimport.OutlookImportSource
import net.thunderbird.library.outlook.pst.PstException
import net.thunderbird.library.outlook.pst.PstFile
import net.thunderbird.library.outlook.pst.PstFolder
import net.thunderbird.library.outlook.pst.PstMessage

private const val TAG = "OutlookImportSource"
private const val DEFAULT_FILE_NAME = "Outlook"

/** Types of items that aren't emails. Unknown types are imported, so that nothing gets lost unnoticed. */
private val IGNORED_CLASSES = listOf(
    "IPM.AbchPerson",
    "IPM.Activity",
    "IPM.Appointment",
    "IPM.Configuration",
    "IPM.Contact",
    "IPM.DistList",
    "IPM.Microsoft",
    "IPM.StickyNote",
    "IPM.Task",
)

private val FATAL_EXCEPTIONS = listOf(
    CancellationException::class,
    OutlookImportException::class,
    IOException::class,
    SQLException::class,
)

internal class LegacyOutlookImportSource(
    private val context: Context,
    private val fileReader: OutlookFileReader,
    private val folders: OutlookFolders,
    private val messageConverter: OutlookMessageConverter,
    private val messageStoreManager: MessageStoreManager,
    private val saveMessageDataCreator: SaveMessageDataCreator,
    private val localMessageUidPrefixProvider: LocalMessageUidPrefixProvider,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OutlookImportSource {
    override suspend fun openFile(uri: String): OutlookFile = withContext(ioDispatcher) {
        fileReader.keepAccess(uri)
        fileReader.open(uri).use { file ->
            var damagedFolderCount = 0
            val pstFolders = file.readFolders(
                onDamagedFolder = { e ->
                    logger.warn(TAG, e) { "Failed to read a folder" }
                    damagedFolderCount++
                },
            )
            OutlookFile(
                id = file.stringId,
                name = fileReader.getName(uri) ?: DEFAULT_FILE_NAME,
                folders = pstFolders
                    .filter { it.containsMail && it.messageIds.isNotEmpty() }
                    .map { it.toOutlookFolder() },
                damagedFolderCount = damagedFolderCount,
            )
        }
    }

    override fun releaseFile(uri: String) = fileReader.releaseAccess(uri)

    override suspend fun importMessages(
        accountId: AccountId,
        outlookImport: OutlookImport,
        listener: OutlookImportListener,
    ) = withContext(ioDispatcher) {
        fileReader.open(outlookImport.fileUri).use { file ->
            // The file could have been replaced in the meantime.
            if (file.stringId != outlookImport.fileId) throw OutlookImportException.FileUnavailable(cause = null)

            val pstFolders = file.readFolders().associateBy { it.id }
            outlookImport.folders.filterNot { it.isDone }.forEach { folder ->
                val pstFolder = pstFolders[folder.id] ?: throw OutlookImportException.FileUnavailable(cause = null)
                val folderId = folders.getOrCreate(
                    accountId = accountId,
                    fileId = outlookImport.fileId,
                    fileName = outlookImport.fileName,
                    outlookFolderId = folder.id,
                    path = folder.path,
                )

                listener.onFolderStarted(folder.id, pstFolder.messageIds.size)
                pstFolder.messageIds.forEach { messageId ->
                    ensureActive()
                    listener.onBeforeMessage()
                    listener.onMessageProcessed(folder.id, importMessage(accountId, folderId, file, messageId))
                }
                listener.onFolderFinished(folder.id)
                messageStoreManager.getMessageStore(accountId).notifyFolderSettingsChanged()
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun importMessage(accountId: AccountId, folderId: FolderId, file: PstFile, messageId: Int): Result = try {
        val pstMessage = file.readMessage(messageId)
        if (pstMessage.isEmail) {
            saveMessage(accountId, folderId, pstMessage, createUid(file, messageId, pstMessage))
            Result.IMPORTED
        } else {
            Result.SKIPPED
        }
    } catch (e: PstException) {
        logger.warn(TAG, e) { "Message is damaged" }
        Result.FAILED
    } catch (e: Exception) {
        // Problems with the storage or with accessing the file affect all messages.
        if (FATAL_EXCEPTIONS.any { it.isInstance(e) }) throw e
        logger.error(TAG, e) { "Failed to convert a message" }
        Result.FAILED
    }

    private fun saveMessage(accountId: AccountId, folderId: FolderId, pstMessage: PstMessage, uid: String) {
        val messageStore = messageStoreManager.getMessageStore(accountId)
        if (messageStore.isMessagePresent(folderId, uid)) return

        messageConverter.convert(pstMessage).use { convertedMessage ->
            val messageData = saveMessageDataCreator
                .createSaveMessageData(convertedMessage.message, MessageDownloadState.FULL)
            messageStore.saveRemoteMessage(folderId, uid, messageData)
        }
    }

    /**
     * Creates an ID that is the same if the message is imported again. The prefix marks messages that don't exist on
     * the server.
     */
    private fun createUid(file: PstFile, messageId: Int, message: PstMessage): String {
        val digest = MessageDigest.getInstance("SHA-256").apply {
            update(file.id)
            update(messageId.toString().toByteArray())
            update(message.searchKey)
        }
        return "${localMessageUidPrefixProvider.get()}outlook-${digest.digest().toHex()}"
    }

    override suspend fun getImportedFiles(accountId: AccountId): List<ImportedFile> = withContext(ioDispatcher) {
        folders.getImportedFiles(accountId)
    }

    override suspend fun deleteImportedFile(accountId: AccountId, fileId: String) = withContext(ioDispatcher) {
        folders.delete(accountId, fileId)
    }

    override fun getFreeSpace(): Long = context.filesDir.usableSpace

    private val PstFile.stringId: String get() = id.toHex()

    private val PstMessage.isEmail: Boolean
        get() = IGNORED_CLASSES.none { ignoredClass ->
            messageClass.equals(ignoredClass, ignoreCase = true) ||
                messageClass.startsWith("$ignoredClass.", ignoreCase = true)
        }

    private fun PstFolder.toOutlookFolder() = OutlookFile.Folder(
        id = id,
        path = path,
        messageCount = messageIds.size,
        // Attachments are stored in a format that needs a third more space.
        estimatedBytes = totalSize / 3 * 4,
        isIncludedByDefault = type == PstFolder.Type.REGULAR,
    )

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
