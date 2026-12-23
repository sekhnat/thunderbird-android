package net.thunderbird.app.common.feature.mail.outlookimport

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.thunderbird.app.common.R
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.outlookimport.OutlookImportManager
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named

/**
 * Handles the buttons of the import notification.
 */
class OutlookImportActionReceiver : BroadcastReceiver(), KoinComponent {
    private val manager: OutlookImportManager by inject()
    private val coroutineScope: CoroutineScope by inject(named("AppCoroutineScope"))

    override fun onReceive(context: Context, intent: Intent) {
        val accountId = intent.getStringExtra(EXTRA_ACCOUNT_ID)?.let { AccountIdFactory.of(it) } ?: return
        val action = Action.entries.firstOrNull { it.name == intent.action } ?: return

        val pendingResult = goAsync()
        coroutineScope.launch {
            try {
                when (action) {
                    Action.PAUSE -> manager.pause(accountId)
                    Action.CANCEL -> manager.cancel(accountId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    enum class Action(@StringRes val label: Int) {
        PAUSE(R.string.outlook_import_notification_pause_action),
        CANCEL(R.string.outlook_import_notification_cancel_action),
    }

    companion object {
        private const val EXTRA_ACCOUNT_ID = "accountId"

        fun createIntent(context: Context, accountId: AccountId, action: Action): Intent {
            return Intent(context, OutlookImportActionReceiver::class.java)
                .setAction(action.name)
                .putExtra(EXTRA_ACCOUNT_ID, accountId.toString())
        }
    }
}
