package net.thunderbird.app.common.feature.mail.sending

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fsck.k9.activity.UndoSendActivity
import com.fsck.k9.notification.NotificationActionCreator
import com.fsck.k9.notification.NotificationChannelManager
import com.fsck.k9.notification.NotificationResourceProvider
import com.fsck.k9.sending.UnsentMessage
import com.fsck.k9.sending.UnsentMessageNotifier
import kotlin.time.Clock
import net.thunderbird.app.common.R
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager

/** Outside of the range used for the other notifications. */
private const val NOTIFICATION_ID = 0x4D530000

internal class AndroidUnsentMessageNotifier(
    private val context: Context,
    private val notificationManager: NotificationManagerCompat,
    private val notificationChannelManager: NotificationChannelManager,
    private val notificationActionCreator: NotificationActionCreator,
    private val resourceProvider: NotificationResourceProvider,
    private val outboxFolderManager: OutboxFolderManager,
    private val clock: Clock,
) : UnsentMessageNotifier {
    private var shownMessages = emptySet<UnsentMessage>()

    @SuppressLint("MissingPermission")
    @Synchronized
    override fun update(messages: List<UnsentMessage>) {
        for (message in shownMessages - messages.toSet()) {
            notificationManager.cancel(message.notificationTag, NOTIFICATION_ID)
        }
        if (notificationManager.areNotificationsEnabled()) {
            for (message in messages - shownMessages) {
                notificationManager.notify(message.notificationTag, NOTIFICATION_ID, createNotification(message))
            }
        }
        shownMessages = messages.toSet()
    }

    private fun createNotification(message: UnsentMessage): Notification {
        val outboxFolderId = outboxFolderManager.getOutboxFolderIdSync(message.accountId)
        return NotificationCompat.Builder(context, notificationChannelManager.unsentMessagesChannelId)
            .setSmallIcon(resourceProvider.iconSendingMail)
            .setContentTitle(context.getString(R.string.mail_sending_notification_title))
            .setContentText(message.subject)
            .setContentIntent(
                notificationActionCreator.createViewFolderPendingIntent(message.accountId, outboxFolderId),
            )
            .setWhen(message.sendAt.toEpochMilliseconds())
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            // In case the app is closed before the message is sent
            .setTimeoutAfter((message.sendAt - clock.now()).inWholeMilliseconds.coerceAtLeast(1))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSound(null)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .addAction(0, context.getString(R.string.mail_sending_notification_undo_action), createUndoIntent(message))
            .addAction(0, context.getString(R.string.mail_sending_notification_send_action), createSendIntent(message))
            .build()
    }

    private fun createUndoIntent(message: UnsentMessage): PendingIntent {
        // Different messages need different pending intents. Extras are not compared, but the data is.
        val intent = UndoSendActivity.createIntent(context, message.accountId, message.messageId)
            .setData(Uri.fromParts("message", message.notificationTag, null))
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun createSendIntent(message: UnsentMessage): PendingIntent {
        val intent = SendNowReceiver.createIntent(context, message.accountId, message.messageId)
            .setData(Uri.fromParts("message", message.notificationTag, null))
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private val UnsentMessage.notificationTag: String
        get() = "UnsentMessage:$messageId"
}
