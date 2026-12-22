package net.thunderbird.app.common.feature.mail.download

import android.content.Context
import app.k9mail.legacy.mailstore.FolderDetailsAccessor
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.backend.api.MessageDownloadListener
import com.fsck.k9.mail.AuthenticationFailedException
import com.fsck.k9.mail.CertificateValidationException
import com.fsck.k9.mail.MissingCapabilityException
import java.io.IOException
import java.security.cert.CertificateException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.DownloadableFolders
import net.thunderbird.feature.mail.download.FolderDownloadListener
import net.thunderbird.feature.mail.download.FolderSize
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MailDownloadSource
import net.thunderbird.feature.mail.folder.FolderId

/** Makes a sync look at all messages of a folder. */
private const val VISIBLE_LIMIT_ALL = 0

private val GMAIL_HOSTS = listOf("gmail.com", "googlemail.com")

internal class LegacyMailDownloadSource(
    private val context: Context,
    private val messageStoreManager: MessageStoreManager,
    private val backendManager: BackendManager,
    private val accountManager: LegacyAccountManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MailDownloadSource {
    override suspend fun getFolders(accountId: AccountId): DownloadableFolders = withContext(ioDispatcher) {
        val account = accountManager.findById(accountId)
        val excludedFolderIds = setOf(account?.spamFolderId, account?.trashFolderId)
        val folders = getUniqueFolders(accountId, account).map { (id, name) ->
            DownloadableFolders.Folder(id, name, isIncludedByDefault = id !in excludedFolderIds)
        }
        val host = account?.incomingServerSettings?.host.orEmpty().lowercase()

        DownloadableFolders(
            folders = folders.sortedWith(compareBy({ it.id != account?.inboxFolderId }, { it.name.lowercase() })),
            hasFolderWithAllMessages = GMAIL_HOSTS.any { host.endsWith(it) },
        )
    }

    /**
     * Older versions could create multiple local folders for the same folder on the server. Only the one that is used
     * as special folder is relevant.
     */
    private fun getUniqueFolders(accountId: AccountId, account: LegacyAccount?): List<LocalFolder> {
        val specialFolderIds = setOf(
            account?.inboxFolderId,
            account?.draftsFolderId,
            account?.sentFolderId,
            account?.archiveFolderId,
            account?.spamFolderId,
            account?.trashFolderId,
        )
        return messageStoreManager.getMessageStore(accountId)
            .getFolders(excludeLocalOnly = true) { LocalFolder(it.id, it.name, it.serverId) }
            .sortedByDescending { it.id in specialFolderIds }
            .distinctBy { it.serverId }
    }

    override suspend fun getFolderSize(accountId: AccountId, folderId: FolderId): FolderSize {
        return withContext(ioDispatcher) {
            translateExceptions {
                val folderServerId = getFolderServerId(accountId, folderId)
                val summary = backendManager.getBackend(accountId).getServerFolderSummary(folderServerId)
                FolderSize(summary.messageCount, summary.estimatedSize)
            }
        }
    }

    override suspend fun downloadFolder(accountId: AccountId, folderId: FolderId, listener: FolderDownloadListener) {
        withContext(ioDispatcher) {
            translateExceptions {
                val folderServerId = getFolderServerId(accountId, folderId)
                backendManager.getBackend(accountId)
                    .downloadAllMessages(folderServerId, MessageDownloadListenerAdapter(listener))
            }
            // Otherwise changes to older messages, like reading them on another device, would be ignored.
            messageStoreManager.getMessageStore(accountId).setVisibleLimit(folderId, VISIBLE_LIMIT_ALL)
        }
    }

    override fun getFreeSpace(): Long = context.filesDir.usableSpace

    private fun getFolderServerId(accountId: AccountId, folderId: FolderId): String {
        return messageStoreManager.getMessageStore(accountId)
            .getFolder(folderId, FolderDetailsAccessor::serverId)
            ?: throw MailDownloadException.FolderFailed(cause = null)
    }

    private suspend fun <T> translateExceptions(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: MessagingException) {
            val causes = generateSequence<Throwable>(e) { it.cause }
            throw when {
                causes.any { it.isLoginProblem } -> MailDownloadException.LoginFailed(e)
                causes.any { it is IOException } -> MailDownloadException.ConnectionFailed(e)
                else -> MailDownloadException.FolderFailed(e)
            }
        }
    }

    private val Throwable.isLoginProblem: Boolean
        get() = this is AuthenticationFailedException ||
            this is CertificateValidationException ||
            this is CertificateException ||
            this is MissingCapabilityException

    private data class LocalFolder(val id: FolderId, val name: String, val serverId: String?)

    private class MessageDownloadListenerAdapter(
        private val listener: FolderDownloadListener,
    ) : MessageDownloadListener {
        override fun onStarted(totalCount: Int, presentCount: Int) = listener.onStarted(totalCount, presentCount)

        override fun onBeforeBatch() = listener.onBeforeBatch()

        override fun onMessageProcessed(isSuccessful: Boolean) = listener.onMessageProcessed(isSuccessful)
    }
}
