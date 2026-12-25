package com.fsck.k9.ui.messagelist

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.fragment.app.Fragment
import com.fsck.k9.ui.R
import net.thunderbird.feature.mail.messagefile.MessageFileLauncher
import org.koin.android.ext.android.inject

/** Not all apps providing files know the types of emails, so the user can choose any file. */
private val MIME_TYPES = arrayOf("*/*")

/**
 * Lets the user open an email that is stored in a file. Must be created together with the fragment.
 */
internal class MessageFileChooser(private val fragment: Fragment) {
    private val messageFileLauncher: MessageFileLauncher by fragment.inject()
    private val documentLauncher = fragment.registerForActivityResult(OpenDocument()) { uri ->
        if (uri != null) fragment.startActivity(messageFileLauncher.createIntent(uri))
    }

    fun chooseFile() = try {
        documentLauncher.launch(MIME_TYPES)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(fragment.requireContext(), R.string.error_activity_not_found, Toast.LENGTH_LONG).show()
    }
}
