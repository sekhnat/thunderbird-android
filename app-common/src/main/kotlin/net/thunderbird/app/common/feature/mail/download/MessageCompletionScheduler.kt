package net.thunderbird.app.common.feature.mail.download

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import net.thunderbird.core.android.account.CompleteMessageDownload
import net.thunderbird.feature.account.AccountId

private const val INITIAL_BACKOFF_DELAY_SECONDS = 30L

/**
 * Starts [MessageCompletionWorker] as soon as there is a suitable connection.
 */
class MessageCompletionScheduler(private val workManager: WorkManager) {
    /**
     * Does nothing if messages are already being downloaded. The running job also looks for new messages.
     */
    suspend fun schedule(accountId: AccountId, setting: CompleteMessageDownload) {
        val workInfos = workManager.getWorkInfosForUniqueWorkFlow(getWorkName(accountId)).first()
        if (workInfos.none { it.state == WorkInfo.State.RUNNING }) reschedule(accountId, setting)
    }

    /**
     * Applies a changed setting, even if messages are being downloaded.
     */
    fun reschedule(accountId: AccountId, setting: CompleteMessageDownload) {
        enqueue(accountId, setting, ExistingWorkPolicy.REPLACE)
    }

    /**
     * Continues after the current job.
     */
    fun scheduleNextRun(accountId: AccountId, setting: CompleteMessageDownload) {
        enqueue(accountId, setting, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    fun cancel(accountId: AccountId) {
        workManager.cancelUniqueWork(getWorkName(accountId))
    }

    private fun enqueue(accountId: AccountId, setting: CompleteMessageDownload, policy: ExistingWorkPolicy) {
        val networkType = setting.toNetworkType() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .setRequiresStorageNotLow(true)
            .build()
        val request = OneTimeWorkRequestBuilder<MessageCompletionWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(MessageCompletionWorker.EXTRA_ACCOUNT_ID to accountId.toString()))
            .build()
        workManager.enqueueUniqueWork(getWorkName(accountId), policy, request)
    }

    private fun getWorkName(accountId: AccountId) = "MessageCompletion:$accountId"
}

/**
 * Returns `null` if nothing should be downloaded.
 */
internal fun CompleteMessageDownload.toNetworkType(): NetworkType? = when (this) {
    CompleteMessageDownload.ALWAYS -> NetworkType.CONNECTED
    CompleteMessageDownload.WIFI_AND_MOBILE_DATA -> NetworkType.NOT_ROAMING
    CompleteMessageDownload.WIFI_ONLY -> NetworkType.UNMETERED
    CompleteMessageDownload.NEVER -> null
}
