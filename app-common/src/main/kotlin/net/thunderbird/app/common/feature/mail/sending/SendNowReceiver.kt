package net.thunderbird.app.common.feature.mail.sending

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fsck.k9.sending.MessageSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.message.MessageId
import net.thunderbird.feature.mail.message.MessageIdFactory
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named

/**
 * Handles the button to send a waiting message right away.
 */
class SendNowReceiver : BroadcastReceiver(), KoinComponent {
    private val messageSender: MessageSender by inject()
    private val coroutineScope: CoroutineScope by inject(named("AppCoroutineScope"))

    override fun onReceive(context: Context, intent: Intent) {
        val accountId = intent.getStringExtra(EXTRA_ACCOUNT_ID)?.let { AccountIdFactory.of(it) } ?: return
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID)?.let { MessageIdFactory.of(it) } ?: return

        val pendingResult = goAsync()
        coroutineScope.launch {
            try {
                messageSender.sendNow(accountId, messageId)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_ACCOUNT_ID = "accountId"
        private const val EXTRA_MESSAGE_ID = "messageId"

        fun createIntent(context: Context, accountId: AccountId, messageId: MessageId): Intent {
            return Intent(context, SendNowReceiver::class.java)
                .putExtra(EXTRA_ACCOUNT_ID, accountId.toString())
                .putExtra(EXTRA_MESSAGE_ID, messageId.toString())
        }
    }
}
