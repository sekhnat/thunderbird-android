package net.thunderbird.feature.mail.messagefile

import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Displays an email that is stored in a file.
 */
interface MessageFileViewer {
    /**
     * Fills the screen.
     */
    @Composable
    fun Content(uri: String, onClose: () -> Unit)
}

/**
 * Displays the header, the text and the attachments of a message the same way as those of other messages.
 */
interface MessageFileBody {
    @Composable
    fun Content(file: MessageFile, modifier: Modifier)
}

/**
 * Lets the user choose one of the folders of an account.
 */
fun interface FolderChooser {
    fun createContract(): ActivityResultContract<AccountId, ChosenFolder?>
}

data class ChosenFolder(
    val accountId: AccountId,
    val folderId: FolderId,
    val name: String,
)

/**
 * Opens the screen for displaying a file.
 */
interface MessageFileLauncher {
    /**
     * Whether a file seems to contain an email.
     */
    fun isMessageFile(fileName: String?, mimeType: String?): Boolean

    fun createIntent(uri: Uri): Intent
}
