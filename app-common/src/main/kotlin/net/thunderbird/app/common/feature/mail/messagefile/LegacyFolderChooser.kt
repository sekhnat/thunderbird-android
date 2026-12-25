package net.thunderbird.app.common.feature.mail.messagefile

import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import com.fsck.k9.ui.choosefolder.ChooseFolderActivity
import com.fsck.k9.ui.choosefolder.ChooseFolderResultContract
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.messagefile.ChosenFolder
import net.thunderbird.feature.mail.messagefile.FolderChooser

internal class LegacyFolderChooser : FolderChooser {
    override fun createContract(): ActivityResultContract<AccountId, ChosenFolder?> = Contract()

    private class Contract : ActivityResultContract<AccountId, ChosenFolder?>() {
        private val contract = ChooseFolderResultContract(ChooseFolderActivity.Action.CHOOSE)

        override fun createIntent(context: Context, input: AccountId): Intent {
            return contract.createIntent(context, ChooseFolderResultContract.Input(input))
        }

        override fun parseResult(resultCode: Int, intent: Intent?): ChosenFolder? {
            return contract.parseResult(resultCode, intent)
                ?.let { ChosenFolder(it.accountId, it.folderId, it.folderDisplayName) }
        }
    }
}
