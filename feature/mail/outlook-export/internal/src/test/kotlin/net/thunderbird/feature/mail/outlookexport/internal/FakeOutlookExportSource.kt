package net.thunderbird.feature.mail.outlookexport.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.outlookexport.OutlookExport
import net.thunderbird.feature.mail.outlookexport.OutlookExportScheduler
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.CompletionListener
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportListener
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.ExportableFolder
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource.Result
import net.thunderbird.feature.mail.outlookexport.OutlookExportStore

internal class FakeOutlookExportSource : OutlookExportSource {
    var folders = emptyList<ExportableFolder>()
    var results = emptyList<Result>()
    var onComplete: suspend (CompletionListener) -> Unit = {}
    var onExport: suspend () -> Unit = {}
    val calls = mutableListOf<String>()

    override suspend fun getFolders(accountId: AccountId): List<ExportableFolder> = folders

    override fun suggestFileName(accountId: AccountId) = "Work.pst"

    override fun keepAccess(uri: String) {
        calls += "keepAccess $uri"
    }

    override fun releaseFile(uri: String) {
        calls += "releaseFile $uri"
    }

    override fun deleteFile(uri: String) {
        calls += "deleteFile $uri"
    }

    override suspend fun completeMessages(
        accountId: AccountId,
        folderIds: List<FolderId>,
        listener: CompletionListener,
    ) {
        calls += "completeMessages"
        onComplete(listener)
    }

    override suspend fun exportMessages(accountId: AccountId, outlookExport: OutlookExport, listener: ExportListener) {
        calls += "exportMessages"
        listener.onStarted(results.size)
        listener.onFolderStarted("Inbox")
        results.forEach(listener::onMessageProcessed)
        onExport()
    }
}

internal class FakeOutlookExportScheduler : OutlookExportScheduler {
    val calls = mutableListOf<String>()

    override fun schedule(accountId: AccountId) {
        calls += "schedule"
    }

    override fun cancel(accountId: AccountId) {
        calls += "cancel"
    }
}

internal class InMemoryOutlookExportStore : OutlookExportStore {
    private val exports = mutableMapOf<AccountId, String>()

    override fun load(accountId: AccountId): String? = exports[accountId]

    override fun save(accountId: AccountId, outlookExport: String?) {
        if (outlookExport == null) exports.remove(accountId) else exports[accountId] = outlookExport
    }
}
