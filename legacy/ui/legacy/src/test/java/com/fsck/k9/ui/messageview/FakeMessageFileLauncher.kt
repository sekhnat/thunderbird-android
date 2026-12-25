package com.fsck.k9.ui.messageview

import android.content.Intent
import android.net.Uri
import net.thunderbird.feature.mail.messagefile.MessageFileLauncher

internal const val ACTION_OPEN_MESSAGE_FILE = "openMessageFile"

internal class FakeMessageFileLauncher : MessageFileLauncher {
    override fun isMessageFile(fileName: String?, mimeType: String?) = fileName?.endsWith(".eml") == true

    override fun createIntent(uri: Uri): Intent {
        // The tests don't use an activity.
        return Intent(ACTION_OPEN_MESSAGE_FILE, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
