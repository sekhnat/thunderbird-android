package net.thunderbird.app.common.feature.search.index

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import app.k9mail.feature.launcher.FeatureLauncherActivity
import app.k9mail.feature.launcher.FeatureLauncherTarget
import com.fsck.k9.notification.NotificationChannelManager
import com.fsck.k9.notification.NotificationResourceProvider
import net.thunderbird.app.common.R
import net.thunderbird.feature.search.index.SearchIndex

class SearchIndexNotificationController(
    private val context: Context,
    private val notificationChannelManager: NotificationChannelManager,
    private val resourceProvider: NotificationResourceProvider,
) {
    fun createProgressNotification(progress: SearchIndex.Progress): Notification {
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            FeatureLauncherActivity.getIntent(context, FeatureLauncherTarget.SearchIndex),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.resources.getQuantityString(
            R.plurals.search_index_notification_progress,
            progress.totalCount,
            progress.processedCount,
            progress.totalCount,
            progress.percentage,
        )
        return NotificationCompat.Builder(context, notificationChannelManager.miscellaneousChannelId)
            .setSmallIcon(resourceProvider.iconBackgroundWorkNotification)
            .setContentTitle(context.getString(R.string.search_index_notification_title))
            .setContentText(text)
            .setProgress(progress.totalCount, progress.processedCount, false)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .build()
    }

    companion object {
        /** Outside of the range used for the other notifications. */
        const val NOTIFICATION_ID = 0x53490000
    }
}
