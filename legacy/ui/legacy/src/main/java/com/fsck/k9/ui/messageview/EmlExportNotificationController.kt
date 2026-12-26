package com.fsck.k9.ui.messageview

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fsck.k9.notification.NotificationChannelManager
import com.fsck.k9.notification.NotificationResourceProvider
import com.fsck.k9.ui.R
import com.fsck.k9.ui.base.R as BaseR

private const val NOTIFICATION_TAG = "EmlExport"

/** Outside of the range used for the other notifications. */
private const val NOTIFICATION_ID_BASE = 0x454D0000
private const val NOTIFICATION_ID_MASK = 0xFFFF

internal class EmlExportNotificationController(
    private val context: Context,
    private val notificationManager: NotificationManagerCompat,
    private val notificationChannelManager: NotificationChannelManager,
    private val resourceProvider: NotificationResourceProvider,
) {
    fun getNotificationId(id: String): Int = NOTIFICATION_ID_BASE or (id.hashCode() and NOTIFICATION_ID_MASK)

    fun createProgressNotification(id: String, state: EmlExportState): Notification {
        val processedCount = state.result.processedCount
        val text = if (state.isDownloading) {
            context.getString(R.string.eml_export_downloading)
        } else {
            context.getString(R.string.eml_export_notification_progress, processedCount, state.totalCount)
        }
        return createBuilder(id, context.getString(R.string.eml_export_notification_title))
            .setContentText(text)
            .setProgress(state.totalCount, processedCount, state.isDownloading)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(createCancelAction(id))
            .build()
    }

    /**
     * Tells the user that the export ended while the app was in the background.
     */
    @SuppressLint("MissingPermission")
    fun showResult(id: String, result: EmlExportResult, summary: String) {
        val titleResource = if (result.savedCount > 0) {
            R.string.eml_export_notification_finished
        } else {
            R.string.eml_export_notification_failed
        }
        val notification = createBuilder(id, context.getString(titleResource))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .build()
        if (notificationManager.areNotificationsEnabled()) {
            notificationManager.notify(NOTIFICATION_TAG, getNotificationId(id), notification)
        }
    }

    private fun createBuilder(id: String, title: String): NotificationCompat.Builder {
        val contentIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            PendingIntent.getActivity(context, getNotificationId(id), intent, PENDING_INTENT_FLAGS)
        }
        return NotificationCompat.Builder(context, notificationChannelManager.miscellaneousChannelId)
            .setSmallIcon(resourceProvider.iconBackgroundWorkNotification)
            .setContentTitle(title)
            .setContentIntent(contentIntent)
            .setSilent(true)
            .setLocalOnly(true)
            .setShowWhen(false)
    }

    private fun createCancelAction(id: String): NotificationCompat.Action {
        val intent = EmlExportCancelReceiver.createIntent(context, id)
        val pendingIntent = PendingIntent.getBroadcast(context, getNotificationId(id), intent, PENDING_INTENT_FLAGS)
        return NotificationCompat.Action(0, context.getString(BaseR.string.cancel_action), pendingIntent)
    }

    private companion object {
        const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
