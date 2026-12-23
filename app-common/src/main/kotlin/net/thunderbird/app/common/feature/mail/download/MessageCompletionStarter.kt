package net.thunderbird.app.common.feature.mail.download

import app.k9mail.legacy.message.controller.SimpleMessagingListener
import com.fsck.k9.controller.MessagingController
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.CompleteMessageDownload
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MessageCompleter
import net.thunderbird.feature.mail.folder.FolderId

private const val TAG = "MessageCompletionStarter"

/** Starting the app and synchronizing are more important. */
private val START_DELAY = 10.seconds
private val SYNC_DELAY = 3.seconds

/**
 * Starts to download the missing content of messages after each sync, if the user wants that.
 */
class MessageCompletionStarter(
    private val completer: MessageCompleter,
    private val scheduler: MessageCompletionScheduler,
    private val accountManager: LegacyAccountManager,
    private val messagingController: MessagingController,
    private val coroutineScope: CoroutineScope,
    private val logger: Logger,
) {
    private val jobs = ConcurrentHashMap<AccountId, Job>()

    private val messagingListener = object : SimpleMessagingListener() {
        override fun synchronizeMailboxFinished(accountId: AccountId, folderId: FolderId) = onSynchronized(accountId)
    }

    fun init() {
        messagingController.addListener(messagingListener)
        coroutineScope.launch { observeSettings() }
    }

    /**
     * Waits a moment, because there are usually several folders.
     */
    private fun onSynchronized(accountId: AccountId) {
        jobs.compute(accountId) { _, job ->
            job?.takeIf { it.isActive } ?: coroutineScope.launch {
                delay(SYNC_DELAY)
                jobs.remove(accountId)
                val setting = accountManager.findById(accountId)?.completeMessageDownload ?: return@launch
                startSafely(accountId, setting) { scheduler.schedule(accountId, setting) }
            }
        }
    }

    private suspend fun observeSettings() {
        var oldSettings: Map<AccountId, CompleteMessageDownload>? = null
        accountManager.observeAll()
            .map { accounts -> accounts.associate { it.id to it.completeMessageDownload } }
            .distinctUntilChanged()
            .collect { settings ->
                val previousSettings = oldSettings
                oldSettings = settings
                if (previousSettings == null) {
                    delay(START_DELAY)
                    settings.forEach { (accountId, setting) ->
                        startSafely(accountId, setting) { scheduler.schedule(accountId, setting) }
                    }
                } else {
                    // A new account is synchronized soon.
                    settings.filter { (accountId, setting) -> (previousSettings[accountId] ?: setting) != setting }
                        .forEach { (accountId, setting) ->
                            scheduler.cancel(accountId)
                            startSafely(accountId, setting) { scheduler.reschedule(accountId, setting) }
                        }
                    (previousSettings.keys - settings.keys).forEach { scheduler.cancel(it) }
                }
            }
    }

    /**
     * The account can be removed at any time. That must not crash the app.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun startSafely(accountId: AccountId, setting: CompleteMessageDownload, start: suspend () -> Unit) {
        if (setting == CompleteMessageDownload.NEVER) return

        try {
            if (completer.isNeeded(accountId)) start()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, e) { "Failed to look for incomplete messages" }
        }
    }
}
