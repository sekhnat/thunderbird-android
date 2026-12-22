package net.thunderbird.app.common.feature.mail.download

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadScheduler

private const val INITIAL_BACKOFF_DELAY_SECONDS = 30L

internal class WorkManagerMailDownloadScheduler(private val workManager: WorkManager) : MailDownloadScheduler {
    override fun schedule(accountId: AccountId, isMeteredNetworkAllowed: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (isMeteredNetworkAllowed) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .build()
        val request = OneTimeWorkRequestBuilder<MailDownloadWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(MailDownloadWorker.EXTRA_ACCOUNT_ID to accountId.toString()))
            .build()
        workManager.enqueueUniqueWork(getWorkName(accountId), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(accountId: AccountId) {
        workManager.cancelUniqueWork(getWorkName(accountId))
    }

    private fun getWorkName(accountId: AccountId) = "MailDownload:$accountId"
}
