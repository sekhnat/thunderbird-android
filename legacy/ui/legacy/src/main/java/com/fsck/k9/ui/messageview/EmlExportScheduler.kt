package com.fsck.k9.ui.messageview

import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

private const val INITIAL_BACKOFF_DELAY_SECONDS = 30L

/**
 * Runs exports in the background, and starts them again if the app was closed.
 */
internal interface EmlExportScheduler {
    fun schedule(id: String)

    fun cancel(id: String)
}

internal class WorkManagerEmlExportScheduler(private val workManager: WorkManager) : EmlExportScheduler {
    override fun schedule(id: String) {
        val request = OneTimeWorkRequestBuilder<EmlExportWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(EmlExportWorker.EXTRA_EXPORT_ID to id))
            .build()
        workManager.enqueueUniqueWork(getWorkName(id), ExistingWorkPolicy.KEEP, request)
    }

    override fun cancel(id: String) {
        workManager.cancelUniqueWork(getWorkName(id))
    }

    private fun getWorkName(id: String) = "EmlExport:$id"
}
