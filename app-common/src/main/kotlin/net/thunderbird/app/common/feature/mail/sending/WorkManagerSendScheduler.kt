package net.thunderbird.app.common.feature.mail.sending

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.fsck.k9.sending.SendScheduler
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import net.thunderbird.feature.account.AccountId

internal class WorkManagerSendScheduler(private val workManager: WorkManager) : SendScheduler {
    override fun schedule(accountId: AccountId, delay: Duration) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SendWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(SendWorker.EXTRA_ACCOUNT_ID to accountId.toString()))
            .build()
        workManager.enqueueUniqueWork("Send:$accountId", ExistingWorkPolicy.REPLACE, request)
    }
}
