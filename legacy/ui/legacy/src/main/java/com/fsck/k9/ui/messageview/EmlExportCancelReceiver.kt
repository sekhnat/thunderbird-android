package com.fsck.k9.ui.messageview

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named

/**
 * Handles the button of the export notification.
 */
internal class EmlExportCancelReceiver : BroadcastReceiver(), KoinComponent {
    private val manager: EmlExportManager by inject()
    private val coroutineScope: CoroutineScope by inject(named("AppCoroutineScope"))

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_EXPORT_ID) ?: return

        val pendingResult = goAsync()
        coroutineScope.launch {
            try {
                manager.cancel(id)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_EXPORT_ID = "exportId"

        fun createIntent(context: Context, id: String): Intent {
            return Intent(context, EmlExportCancelReceiver::class.java).putExtra(EXTRA_EXPORT_ID, id)
        }
    }
}
