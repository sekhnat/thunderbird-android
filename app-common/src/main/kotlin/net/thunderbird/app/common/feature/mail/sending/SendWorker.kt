package net.thunderbird.app.common.feature.mail.sending

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fsck.k9.sending.MessageSender
import net.thunderbird.feature.account.AccountIdFactory

/**
 * Sends messages that waited in the Outbox.
 */
// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with
// "net.thunderbird.app.common".
class SendWorker(
    private val messageSender: MessageSender,
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val accountId = AccountIdFactory.of(requireNotNull(inputData.getString(EXTRA_ACCOUNT_ID)))
        // If sending fails, it is tried again when checking for new messages.
        messageSender.sendWaitingMessages(accountId)
        return Result.success()
    }

    companion object {
        const val EXTRA_ACCOUNT_ID = "accountId"
    }
}
