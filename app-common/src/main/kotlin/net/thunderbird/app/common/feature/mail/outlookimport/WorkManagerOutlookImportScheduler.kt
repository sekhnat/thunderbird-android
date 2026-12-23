package net.thunderbird.app.common.feature.mail.outlookimport

import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.OutlookImportScheduler

private const val INITIAL_BACKOFF_DELAY_SECONDS = 30L

internal class WorkManagerOutlookImportScheduler(private val workManager: WorkManager) : OutlookImportScheduler {
    override fun schedule(accountId: AccountId) {
        val request = OneTimeWorkRequestBuilder<OutlookImportWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(OutlookImportWorker.EXTRA_ACCOUNT_ID to accountId.toString()))
            .build()
        workManager.enqueueUniqueWork(getWorkName(accountId), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(accountId: AccountId) {
        workManager.cancelUniqueWork(getWorkName(accountId))
    }

    private fun getWorkName(accountId: AccountId) = "OutlookImport:$accountId"
}
