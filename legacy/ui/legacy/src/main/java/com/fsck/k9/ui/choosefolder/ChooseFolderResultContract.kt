package com.fsck.k9.ui.choosefolder

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.ui.choosefolder.ChooseFolderActivity.Action
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderId

class ChooseFolderResultContract(
    private val action: Action,
) : ActivityResultContract<ChooseFolderResultContract.Input, ChooseFolderResultContract.Result?>() {

    override fun createIntent(context: Context, input: Input): Intent {
        return ChooseFolderActivity.buildLaunchIntent(
            context = context,
            action = action,
            accountId = input.accountId,
            currentFolderId = input.currentFolderId,
            scrollToFolderId = input.scrollToFolderId,
            messageReference = input.messageReference,
        )
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Result? {
        if (resultCode != Activity.RESULT_OK || intent == null) return null

        val accountId = intent.getStringExtra(ChooseFolderActivity.RESULT_ACCOUNT_ID)
            ?.let { runCatching { AccountIdFactory.of(it) }.getOrNull() }
        val selectedFolderId = ChooseFolderActivity.parseFolderId(
            intent.getStringExtra(ChooseFolderActivity.RESULT_SELECTED_FOLDER_ID),
        )

        // A result without a selected folder is treated like a cancelled selection.
        return if (accountId != null && selectedFolderId != null) {
            Result(
                accountId = accountId,
                folderId = selectedFolderId,
                folderDisplayName = intent.getStringExtra(ChooseFolderActivity.RESULT_FOLDER_DISPLAY_NAME)!!,
                messageReference = intent.getStringExtra(ChooseFolderActivity.RESULT_MESSAGE_REFERENCE),
            )
        } else {
            null
        }
    }

    data class Input(
        val accountId: AccountId,
        val currentFolderId: FolderId? = null,
        val scrollToFolderId: FolderId? = null,
        val messageReference: MessageReference? = null,
    )

    data class Result(
        val accountId: AccountId,
        val folderId: FolderId,
        val folderDisplayName: String,
        val messageReference: String?,
    )
}
