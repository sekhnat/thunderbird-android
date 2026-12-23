package net.thunderbird.app.common.feature.mail.outlookimport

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
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImport.Status

private const val NOTIFICATION_TAG = "OutlookImport"

/** Outside of the range used for the other notifications. */
private const val NOTIFICATION_ID_BASE = 0x4F490000
private const val NOTIFICATION_ID_MASK = 0xFFFF

class OutlookImportNotificationController(
    private val context: Context,
    private val notificationManager: NotificationManagerCompat,
    private val notificationChannelManager: NotificationChannelManager,
    private val resourceProvider: NotificationResourceProvider,
    private val accountManager: LegacyAccountManager,
) {
    fun getNotificationId(accountId: AccountId): Int {
        return NOTIFICATION_ID_BASE or (accountId.hashCode() and NOTIFICATION_ID_MASK)
    }

    fun createProgressNotification(accountId: AccountId, outlookImport: OutlookImport): Notification {
        val total = outlookImport.totalCount
        return createBuilder(accountId, context.getString(R.string.outlook_import_notification_title))
            .setContentText(
                context.getString(R.string.outlook_import_notification_progress, outlookImport.processedCount, total),
            )
            .setProgress(total, outlookImport.processedCount, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(createAction(accountId, OutlookImportActionReceiver.Action.PAUSE))
            .addAction(createAction(accountId, OutlookImportActionReceiver.Action.CANCEL))
            .build()
    }

    /**
     * Tells the user that the import ended while the app was in the background.
     */
    @SuppressLint("MissingPermission")
    fun showResult(accountId: AccountId, outlookImport: OutlookImport) {
        val titleResource = when (outlookImport.status) {
            Status.FINISHED -> R.string.outlook_import_notification_finished
            Status.STORAGE_FULL -> R.string.outlook_import_notification_storage_full
            Status.FILE_UNAVAILABLE -> R.string.outlook_import_notification_file_unavailable
            Status.WAITING, Status.RUNNING, Status.PAUSED -> return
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
        val intent = FeatureLauncherActivity.getIntent(context, FeatureLauncherTarget.OutlookImport(accountId))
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
        action: OutlookImportActionReceiver.Action,
    ): NotificationCompat.Action {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            getNotificationId(accountId) + action.ordinal,
            OutlookImportActionReceiver.createIntent(context, accountId, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action(0, context.getString(action.label), pendingIntent)
    }
}
