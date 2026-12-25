package net.thunderbird.app.common.feature.mail.outlookexport

import android.content.ContentResolver
import android.content.Intent
import android.provider.DocumentsContract
import androidx.core.net.toUri
import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.mail.FetchProfile
import com.fsck.k9.mail.internet.MessageExtractor
import com.fsck.k9.mailstore.LocalFolder
import com.fsck.k9.mailstore.LocalStoreProvider
import java.io.FileNotFoundException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.api.FOLDER_DEFAULT_PATH_DELIMITER
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExportException
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.CompletionListener
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportListener
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportableFolder
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.Result
import net.thunderbird.library.outlook.pst.PstFileWriter

private const val TAG = "OutlookExportSource"

/** The average size of everything except for texts and attachments, like headers and lists. */
private const val ESTIMATED_OVERHEAD = 10_000L

private const val FILE_EXTENSION = ".pst"
private const val DEFAULT_FILE_NAME = "Thunderbird"
private val INVALID_CHARACTERS = Regex("[\\p{Cntrl}\\\\/:*?\"<>|]+")

private const val URI_PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

@Suppress("LongParameterList", "TooManyFunctions")
internal class LegacyOutlookExportSource(
    private val contentResolver: ContentResolver,
    private val accountManager: LegacyAccountManager,
    private val messageStoreManager: MessageStoreManager,
    private val localStoreProvider: LocalStoreProvider,
    private val outboxFolderManager: OutboxFolderManager,
    private val messageCompleter: MissingPartsDownloader,
    private val messageExtractor: MessageExtractor,
    private val getInboxName: () -> String,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OutlookExportSource {
    private val contentReader = OutlookContentReader(messageExtractor, logger)

    override suspend fun getFolders(accountId: AccountId): List<ExportableFolder> = withContext(ioDispatcher) {
        val account = accountManager.findById(accountId)
        val folders = getLocalFolders(accountId)
        val messageStore = messageStoreManager.getMessageStore(accountId)
        val contents = messageStore.getFolderContents().associateBy { it.folderId }
        val incompleteCounts = messageStore.getIncompleteMessages(folders.map { it.id })
            .groupingBy { it.folderId }
            .eachCount()

        folders.mapNotNull { folder ->
            val content = contents[folder.id] ?: return@mapNotNull null
            ExportableFolder(
                id = folder.id,
                name = if (folder.id == account?.inboxFolderId) getInboxName() else folder.name,
                messageCount = content.messageCount,
                incompleteCount = incompleteCounts[folder.id] ?: 0,
                estimatedBytes = content.size + content.messageCount * ESTIMATED_OVERHEAD,
                isIncludedByDefault = folder.id != account?.spamFolderId && folder.id != account?.trashFolderId,
            )
        }.sortedWith(compareBy({ it.id != account?.inboxFolderId }, { it.name.lowercase() }))
    }

    /** Messages in the outbox haven't been sent yet. */
    private suspend fun getLocalFolders(accountId: AccountId): List<ExportedFolder> {
        val outboxFolderId = outboxFolderManager.getOutboxFolderId(accountId)
        return messageStoreManager.getMessageStore(accountId)
            .getFolders(excludeLocalOnly = false) { ExportedFolder(it.id, it.name) }
            .filter { it.id != outboxFolderId }
    }

    override fun suggestFileName(accountId: AccountId): String {
        val name = accountManager.findById(accountId)?.displayName.orEmpty()
            .replace(INVALID_CHARACTERS, " ")
            .trim()
            .ifEmpty { DEFAULT_FILE_NAME }
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "$name $date$FILE_EXTENSION"
    }

    override fun keepAccess(uri: String) = try {
        contentResolver.takePersistableUriPermission(uri.toUri(), URI_PERMISSIONS)
    } catch (e: SecurityException) {
        logger.debug(TAG, e) { "Can't keep access to the file" }
    }

    override fun releaseFile(uri: String) = try {
        contentResolver.releasePersistableUriPermission(uri.toUri(), URI_PERMISSIONS)
    } catch (e: SecurityException) {
        logger.debug(TAG, e) { "There is no access to the file" }
    }

    @Suppress("TooGenericExceptionCaught")
    override fun deleteFile(uri: String) {
        try {
            DocumentsContract.deleteDocument(contentResolver, uri.toUri())
        } catch (_: FileNotFoundException) {
            logger.debug(TAG) { "The file was already deleted" }
        } catch (e: RuntimeException) {
            // Depends on the app providing the file.
            logger.warn(TAG) { "Failed to delete the file: ${e::class.simpleName}" }
        }
        releaseFile(uri)
    }

    override suspend fun completeMessages(
        accountId: AccountId,
        folderIds: List<FolderId>,
        listener: CompletionListener,
    ) = messageCompleter.download(accountId, folderIds, listener)

    override suspend fun exportMessages(
        accountId: AccountId,
        outlookExport: OutlookExport,
        listener: ExportListener,
    ) = withContext(ioDispatcher) {
        val account = accountManager.findById(accountId) ?: throw OutlookExportException.FileUnavailable(null)
        val messageStore = messageStoreManager.getMessageStore(accountId)
        val messages = getLocalFolders(accountId)
            .filter { it.id in outlookExport.folderIds }
            .associateWith { messageStore.getAllMessageServerIds(it.id) }
        listener.onStarted(messages.values.sumOf { it.size })

        val checkState = { ensureActive() }
        OutlookExportFile.open(contentResolver, outlookExport.fileUri.toUri(), checkState).use { file ->
            val writer = PstFileWriter(file, account.displayName)
            val folderTree = OutlookFolderTree(
                writer = writer,
                delimiter = account.folderPathDelimiter.ifEmpty { FOLDER_DEFAULT_PATH_DELIMITER },
                inboxPath = account.inboxFolderId?.let { messageStore.getFolder(it, FolderDetailsAccessor::name) },
                inboxName = getInboxName(),
            )
            messages.forEach { (folder, messageServerIds) ->
                val isInbox = folder.id == account.inboxFolderId
                listener.onFolderStarted(if (isInbox) getInboxName() else folder.name)
                val outlookFolderId = folderTree.getOrCreate(folder.name)
                val localFolder = localStoreProvider.getInstance(accountId).getFolder(folder.id).apply { open() }
                messageServerIds.forEach { messageServerId ->
                    checkState()
                    val isDraft = folder.id == account.draftsFolderId
                    exportMessage(writer, outlookFolderId, localFolder, messageServerId, isDraft)
                        ?.let(listener::onMessageProcessed)
                }
            }
            writer.finish()
            file.finish()
        }
    }

    /**
     * @return `null` if the message was deleted in the meantime.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun exportMessage(
        writer: PstFileWriter,
        outlookFolderId: Int,
        localFolder: LocalFolder,
        messageServerId: String,
        isDraft: Boolean,
    ): Result? = try {
        localFolder.getMessage(messageServerId)?.let { message ->
            localFolder.fetch(listOf(message), FetchProfile().apply { add(FetchProfile.Item.BODY) }, null)
            val isDownloaded = message.isSet(Flag.X_DOWNLOADED_FULL) || !messageExtractor.hasMissingParts(message)
            val isWritten = OutlookMessage(message, contentReader, isDraft).use {
                writer.addMessage(outlookFolderId, it)
            }
            if (isDownloaded && isWritten) Result.EXPORTED else Result.INCOMPLETE
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutlookExportException) {
        throw e
    } catch (e: Exception) {
        logger.warn(TAG) { "Failed to export a message: ${e::class.simpleName}" }
        Result.FAILED
    }

    private val LegacyAccount.displayName: String get() = name ?: email

    private data class ExportedFolder(val id: FolderId, val name: String)
}
