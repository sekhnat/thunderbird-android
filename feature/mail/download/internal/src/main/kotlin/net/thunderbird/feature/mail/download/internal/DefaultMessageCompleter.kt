package net.thunderbird.feature.mail.download.internal

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.IncompleteMessage
import net.thunderbird.feature.mail.download.MailDownloadException
import net.thunderbird.feature.mail.download.MessageCompleter
import net.thunderbird.feature.mail.download.MessageCompleter.Result
import net.thunderbird.feature.mail.download.MessageCompletionSource
import net.thunderbird.feature.mail.download.MessageCompletionSource.CompletionListener
import net.thunderbird.feature.mail.download.MessageCompletionSource.MessagesInFolder
import net.thunderbird.feature.mail.download.MessageCompletionStore
import net.thunderbird.feature.mail.folder.FolderId

private const val TAG = "MessageCompleter"

/** If there is only one connection, a regular sync and actions of the user have to wait for the current batch. */
internal const val BATCH_SIZE = 10
internal val MAX_BATCH_DURATION = 20.seconds

/** The system stops background jobs after 10 minutes. */
internal val MAX_RUN_DURATION = 8.minutes

internal class DefaultMessageCompleter(
    private val source: MessageCompletionSource,
    private val store: MessageCompletionStore,
    private val logger: Logger,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MessageCompleter {
    override suspend fun isNeeded(accountId: AccountId): Boolean = withContext(ioDispatcher) {
        val attempts = CompletionAttempts(accountId, store, logger)
        source.getIncompleteMessages(accountId).any { attempts.isAllowed(it) }
    }

    override suspend fun run(accountId: AccountId): Result = withContext(ioDispatcher) {
        val startTime = timeSource.markNow()
        val attempts = CompletionAttempts(accountId, store, logger)
        val skippedFolderIds = mutableSetOf<FolderId>()

        var result: Result? = null
        while (result == null) {
            ensureActive()
            val messages = getNextMessages(accountId, attempts, skippedFolderIds)
            result = when {
                messages == null || !hasFreeSpace() -> Result.DONE
                startTime.elapsedNow() >= MAX_RUN_DURATION -> Result.UNFINISHED
                else -> completeMessages(accountId, messages, attempts, skippedFolderIds)
            }
        }
        result
    }

    private suspend fun getNextMessages(
        accountId: AccountId,
        attempts: CompletionAttempts,
        skippedFolderIds: Set<FolderId>,
    ): MessagesInFolder? {
        val incompleteMessages = source.getIncompleteMessages(accountId)
        attempts.retainAll(incompleteMessages)

        val nextMessages = incompleteMessages
            .filter { it.folderId !in skippedFolderIds && attempts.isAllowed(it) }
            // Messages that cause problems must not hold up the others.
            .sortedBy { attempts.hasAttempt(it) }
            .take(BATCH_SIZE)
        val folderId = nextMessages.firstOrNull()?.folderId ?: return null
        return MessagesInFolder(folderId, nextMessages.filter { it.folderId == folderId }.map { it.messageServerId })
    }

    private suspend fun completeMessages(
        accountId: AccountId,
        messages: MessagesInFolder,
        attempts: CompletionAttempts,
        skippedFolderIds: MutableSet<FolderId>,
    ): Result? {
        return try {
            source.completeMessages(accountId, messages, createListener(messages.folderId, attempts))
            null
        } catch (e: MailDownloadException.ConnectionFailed) {
            logger.warn(TAG, e) { "Lost the connection. Trying again later." }
            Result.CONNECTION_FAILED
        } catch (e: MailDownloadException.LoginFailed) {
            logger.warn(TAG, e) { "Login failed" }
            Result.DONE
        } catch (e: MailDownloadException.FolderFailed) {
            logger.warn(TAG, e) { "Skipping a folder" }
            skippedFolderIds += messages.folderId
            null
        }
    }

    private fun createListener(folderId: FolderId, attempts: CompletionAttempts) = object : CompletionListener {
        private var batchStartTime: TimeMark? = null

        override fun onBeforeMessage(messageServerId: String): Boolean {
            val startTime = batchStartTime ?: timeSource.markNow().also { batchStartTime = it }
            if (startTime.elapsedNow() >= MAX_BATCH_DURATION || !hasFreeSpace()) return false

            attempts.onStarted(IncompleteMessage(folderId, messageServerId))
            return true
        }

        override fun onMessageFailed(messageServerId: String) {
            attempts.onFailed(IncompleteMessage(folderId, messageServerId))
        }
    }

    private fun hasFreeSpace() = source.getFreeSpace() >= MIN_FREE_SPACE
}
