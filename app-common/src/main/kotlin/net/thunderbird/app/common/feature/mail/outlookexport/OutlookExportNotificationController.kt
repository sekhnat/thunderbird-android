package net.thunderbird.app.common.feature.mail.outlookexport

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.k9mail.feature.launcher.FeatureLauncherActivity
import app.k9mail.feature.launcher.FeatureLauncherTarget
import com.fsck.k9.notification.NotificationChannelManager
import com.fsck.k9.notification.NotificationResourceProvider
import net.thunderbird.app.common.R
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExport.Status

private const val NOTIFICATION_TAG = "OutlookExport"

/** Outside of the range used for the other notifications. */
private const val NOTIFICATION_ID_BASE = 0x4F450000
private const val NOTIFICATION_ID_MASK = 0xFFFF

class OutlookExportNotificationController(
    private val context: Context,
    private val notificationManager: NotificationManagerCompat,
    private val notificationChannelManager: NotificationChannelManager,
    private val resourceProvider: NotificationResourceProvider,
    private val accountManager: LegacyAccountManager,
) {
    fun getNotificationId(accountId: AccountId): Int {
        return NOTIFICATION_ID_BASE or (accountId.hashCode() and NOTIFICATION_ID_MASK)
    }

    fun createProgressNotification(accountId: AccountId, outlookExport: OutlookExport): Notification {
        val total = outlookExport.totalCount
        return createBuilder(accountId, context.getString(R.string.outlook_export_notification_title))
            .setContentText(
                context.getString(R.string.outlook_export_notification_progress, outlookExport.processedCount, total),
            )
            .setProgress(total, outlookExport.processedCount, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(createAction(accountId, OutlookExportActionReceiver.Action.CANCEL))
            .build()
    }

    /**
     * Tells the user that the export ended while the app was in the background.
     */
    @SuppressLint("MissingPermission")
    fun showResult(accountId: AccountId, outlookExport: OutlookExport) {
        val titleResource = when (outlookExport.status) {
            Status.FINISHED -> R.string.outlook_export_notification_finished

            Status.STORAGE_FULL,
            Status.FILE_UNAVAILABLE,
            Status.INTERRUPTED,
            -> R.string.outlook_export_notification_failed

            Status.WAITING, Status.DOWNLOADING, Status.RUNNING -> return
        }
        val notification = createBuilder(accountId, context.getString(titleResource))
            .setContentText(accountManager.findById(accountId)?.let { it.name ?: it.email })
            .setAutoCancel(true)
            .build()
        if (notificationManager.areNotificationsEnabled()) {
            notificationManager.notify(NOTIFICATION_TAG, getNotificationId(accountId), notification)
        }
    }

    private fun createBuilder(accountId: AccountId, title: String): NotificationCompat.Builder {
        val intent = FeatureLauncherActivity.getIntent(context, FeatureLauncherTarget.OutlookExport(accountId))
        val contentIntent = PendingIntent.getActivity(
            context,
            getNotificationId(accountId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, notificationChannelManager.miscellaneousChannelId)
            .setSmallIcon(resourceProvider.iconBackgroundWorkNotification)
            .setContentTitle(title)
            .setContentIntent(contentIntent)
            .setSilent(true)
            .setLocalOnly(true)
            .setShowWhen(false)
    }

    private fun createAction(
        accountId: AccountId,
        action: OutlookExportActionReceiver.Action,
    ): NotificationCompat.Action {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            getNotificationId(accountId) + action.ordinal,
            OutlookExportActionReceiver.createIntent(context, accountId, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action(0, context.getString(action.label), pendingIntent)
    }
}
