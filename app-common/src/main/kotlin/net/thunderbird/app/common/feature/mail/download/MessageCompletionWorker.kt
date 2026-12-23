package net.thunderbird.app.common.feature.mail.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlin.coroutines.cancellation.CancellationException
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.download.MessageCompleter

private const val TAG = "MessageCompletionWorker"

/**
 * Downloads the missing content of messages.
 */
// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with
// "net.thunderbird.app.common".
class MessageCompletionWorker(
    private val completer: MessageCompleter,
    private val scheduler: MessageCompletionScheduler,
    private val accountManager: LegacyAccountManager,
    private val logger: Logger,
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    @Suppress("TooGenericExceptionCaught")
    override suspend fun doWork(): Result {
        val accountId = AccountIdFactory.of(requireNotNull(inputData.getString(EXTRA_ACCOUNT_ID)))
        val account = accountManager.findById(accountId) ?: return Result.success()

        return try {
            when (completer.run(accountId)) {
                MessageCompleter.Result.DONE -> Result.success()

                MessageCompleter.Result.CONNECTION_FAILED -> Result.retry()

                MessageCompleter.Result.UNFINISHED -> {
                    scheduler.scheduleNextRun(accountId, account.completeMessageDownload)
                    Result.success()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The account might have been removed. Otherwise, this is started again after the next sync.
            logger.error(TAG, e) { "Failed to complete messages" }
            Result.success()
        }
    }

    companion object {
        const val EXTRA_ACCOUNT_ID = "accountId"
    }
}
