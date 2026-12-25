package net.thunderbird.app.common.feature.mail.messagefile

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.fsck.k9.mail.internet.MimeUtility
import net.thunderbird.feature.mail.messagefile.MessageFileLauncher

private const val MIME_TYPE_MESSAGE = "message/rfc822"
private const val MIME_TYPE_OUTLOOK = "application/vnd.ms-outlook"
private const val EXTENSION_OUTLOOK = "msg"
private val EXTENSIONS = listOf("eml", EXTENSION_OUTLOOK)

internal class DefaultMessageFileLauncher(private val context: Context) : MessageFileLauncher {
    /**
     * Outlook uses the same type for other files as well, like the ones containing all emails.
     */
    override fun isMessageFile(fileName: String?, mimeType: String?): Boolean {
        val extension = fileName.orEmpty().substringAfterLast('.', missingDelimiterValue = "").lowercase()
        return extension in EXTENSIONS ||
            MimeUtility.isSameMimeType(mimeType, MIME_TYPE_MESSAGE) ||
            (extension.isEmpty() && MimeUtility.isSameMimeType(mimeType, MIME_TYPE_OUTLOOK))
    }

    override fun createIntent(uri: Uri): Intent {
        return Intent(context, MessageFileActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(uri)
    }
}
