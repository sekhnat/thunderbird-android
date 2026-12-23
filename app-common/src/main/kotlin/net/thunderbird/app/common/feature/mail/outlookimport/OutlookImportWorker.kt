package net.thunderbird.app.common.feature.mail.outlookimport

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImportManager

private const val TAG = "OutlookImportWorker"

/** The system ignores notifications that are updated more often. */
private const val NOTIFICATION_UPDATE_INTERVAL_MILLIS = 1000L

/**
 * Imports the messages of an Outlook file while displaying a notification.
 */
// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with
// "net.thunderbird.app.common".
class OutlookImportWorker(
    private val manager: OutlookImportManager,
    private val notificationController: OutlookImportNotificationController,
    private val accountManager: LegacyAccountManager,
    private val addressList: AddressList,
    private val logger: Logger,
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = coroutineScope {
        val accountId = AccountIdFactory.of(requireNotNull(inputData.getString(EXTRA_ACCOUNT_ID)))
        if (accountManager.findById(accountId) == null) return@coroutineScope Result.success()

        val notificationJob = launch { updateNotification(accountId) }
        val isDone = try {
            manager.run(accountId)
        } finally {
            notificationJob.cancel()
        }

        // The messages were not added by a regular sync.
        addressList.update(accountId, isComplete = isDone)

        if (isDone) {
            manager.observe(accountId).first()?.let { notificationController.showResult(accountId, it) }
            Result.success()
        } else {
            Result.retry()
        }
    }

    private suspend fun updateNotification(accountId: AccountId) {
        manager.observe(accountId).filterNotNull().conflate().collect { outlookImport ->
            showForegroundNotification(accountId, outlookImport)
            delay(NOTIFICATION_UPDATE_INTERVAL_MILLIS)
        }
    }

    private suspend fun showForegroundNotification(accountId: AccountId, outlookImport: OutlookImport) {
        val notificationId = notificationController.getNotificationId(accountId)
        val notification = notificationController.createProgressNotification(accountId, outlookImport)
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
            // Not allowed if the system started this in the background. The import is split into shorter parts then.
            logger.debug(TAG, e) { "Can't display the notification of a foreground service" }
        }
    }

    companion object {
        const val EXTRA_ACCOUNT_ID = "accountId"
    }
}
