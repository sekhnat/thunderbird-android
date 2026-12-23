package net.thunderbird.app.common.feature.search.index

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import net.thunderbird.feature.search.index.SearchIndexScheduler

private const val WORK_NAME = "SearchIndex"
private const val INITIAL_BACKOFF_DELAY_SECONDS = 30L

internal class WorkManagerSearchIndexScheduler(private val workManager: WorkManager) : SearchIndexScheduler {
    override fun schedule() {
        val request = OneTimeWorkRequestBuilder<SearchIndexWorker>()
            .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    override fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
    }
}
