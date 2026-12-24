package com.fsck.k9.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.fsck.k9.activity.compose.MessageActions
import com.fsck.k9.sending.MessageSender
import com.fsck.k9.sending.MessageSender.UndoResult
import com.fsck.k9.ui.R
import com.fsck.k9.ui.base.BaseActivity
import com.fsck.k9.ui.base.ThemeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.message.MessageId
import net.thunderbird.feature.mail.message.MessageIdFactory
import org.koin.android.ext.android.inject

/**
 * Prevents a message from being sent and opens it in the composer. This has no user interface of its own.
 */
class UndoSendActivity : BaseActivity(ThemeType.DIALOG) {
    private val messageSender: MessageSender by inject()

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val accountId = intent.getStringExtra(EXTRA_ACCOUNT_ID)?.let { AccountIdFactory.of(it) }
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID)?.let { MessageIdFactory.of(it) }
        if (accountId == null || messageId == null) {
            finish()
            return
        }

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { messageSender.undo(accountId, messageId) }
            showResult(result)
            finish()
        }
    }

    private fun showResult(result: UndoResult) {
        when (result) {
            is UndoResult.Success -> {
                MessageActions.actionEditUnsentMessage(this, result.draft, result.relatedFlag)
            }

            UndoResult.TooLate -> showToast(R.string.undo_send_too_late)

            UndoResult.StillInOutbox -> showToast(R.string.undo_send_still_in_outbox)
        }
    }

    private fun showToast(text: Int) {
        Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val EXTRA_ACCOUNT_ID = "accountId"
        private const val EXTRA_MESSAGE_ID = "messageId"

        fun createIntent(context: Context, accountId: AccountId, messageId: MessageId): Intent {
            return Intent(context, UndoSendActivity::class.java)
                .putExtra(EXTRA_ACCOUNT_ID, accountId.toString())
                .putExtra(EXTRA_MESSAGE_ID, messageId.toString())
        }
    }
}
