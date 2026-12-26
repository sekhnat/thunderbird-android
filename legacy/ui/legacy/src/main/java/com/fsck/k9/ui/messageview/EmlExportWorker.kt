package com.fsck.k9.ui.messageview

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.widget.Toast
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.fsck.k9.ui.messageview.EmlExportManager.FinishedExport
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.thunderbird.components.core.logging.Logger

private const val TAG = "EmlExportWorker"

/** The system ignores notifications that are updated more often. */
private const val NOTIFICATION_UPDATE_INTERVAL_MILLIS = 1000L

/**
 * Exports emails while displaying a notification.
 */
// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with "com.fsck.k9".
internal class EmlExportWorker internal constructor(
    private val manager: EmlExportManager,
    private val notificationController: EmlExportNotificationController,
    private val messages: EmlExportMessages,
    private val logger: Logger,
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    @Suppress("TooGenericExceptionCaught")
    override suspend fun doWork(): Result = coroutineScope {
        val id = requireNotNull(inputData.getString(EXTRA_EXPORT_ID))
        val state = MutableStateFlow<EmlExportState?>(null)
        val notificationJob = launch { updateNotification(id, state) }
        val finishedExport = try {
            manager.run(id) { state.value = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, e) { "Unexpected error. Trying again later." }
            return@coroutineScope Result.retry()
        } finally {
            notificationJob.cancel()
        }

        if (finishedExport != null) showResult(id, finishedExport)
        Result.success()
    }

    private suspend fun updateNotification(id: String, state: StateFlow<EmlExportState?>) {
        state.filterNotNull().collect {
            showForegroundNotification(id, it)
            delay(NOTIFICATION_UPDATE_INTERVAL_MILLIS)
        }
    }

    private suspend fun showForegroundNotification(id: String, state: EmlExportState) {
        val notificationId = notificationController.getNotificationId(id)
        val notification = notificationController.createProgressNotification(id, state)
        val foregroundInfo = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)

            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

            else -> ForegroundInfo(notificationId, notification)
        }
        try {
            setForeground(foregroundInfo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            // Not allowed if the system started this in the background. The time for the export is limited then.
            logger.debug(TAG, e) { "Can't display the notification of a foreground service" }
        }
    }

    private suspend fun showResult(id: String, finishedExport: FinishedExport) {
        val summary = messages.getSummary(finishedExport.result, finishedExport.location)
        notificationController.showResult(id, finishedExport.result, summary.joinToString("\n"))
        if (isAppVisible()) {
            withContext(Dispatchers.Main) {
                summary.forEach { Toast.makeText(applicationContext, it, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun isAppVisible(): Boolean {
        val processInfo = RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        return processInfo.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        const val EXTRA_EXPORT_ID = "exportId"
    }
}
