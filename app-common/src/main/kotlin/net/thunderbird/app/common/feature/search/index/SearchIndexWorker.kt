package net.thunderbird.app.common.feature.search.index

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.search.index.SearchIndex
import net.thunderbird.feature.search.index.SearchIndexManager

private const val TAG = "SearchIndexWorker"

/** The system ignores notifications that are updated more often. */
private const val NOTIFICATION_UPDATE_INTERVAL_MILLIS = 1000L

/**
 * Adds messages to the search index while displaying a notification.
 */
// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with
// "net.thunderbird.app.common".
class SearchIndexWorker(
    private val manager: SearchIndexManager,
    private val notificationController: SearchIndexNotificationController,
    private val logger: Logger,
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = coroutineScope {
        val notificationJob = launch { updateNotification() }
        val isDone = try {
            manager.run()
        } finally {
            notificationJob.cancel()
        }

        if (isDone) Result.success() else Result.retry()
    }

    private suspend fun updateNotification() {
        manager.observe().mapNotNull { it.progress }.conflate().collect { progress ->
            showForegroundNotification(progress)
            delay(NOTIFICATION_UPDATE_INTERVAL_MILLIS)
        }
    }

    private suspend fun showForegroundNotification(progress: SearchIndex.Progress) {
        val notificationId = SearchIndexNotificationController.NOTIFICATION_ID
        val notification = notificationController.createProgressNotification(progress)
        val foregroundInfo = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

            else -> ForegroundInfo(notificationId, notification)
        }
        try {
            setForeground(foregroundInfo)
        } catch (e: IllegalStateException) {
            // Not allowed if the system started this in the background. The work is split into shorter parts then.
            logger.debug(TAG, e) { "Can't display the notification of a foreground service" }
        }
    }
}
