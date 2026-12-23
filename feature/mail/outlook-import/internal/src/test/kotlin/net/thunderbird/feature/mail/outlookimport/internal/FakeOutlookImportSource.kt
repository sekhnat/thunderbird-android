package net.thunderbird.feature.mail.outlookimport.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.ImportedFile
import net.thunderbird.feature.mail.outlookimport.OutlookFile
import net.thunderbird.feature.mail.outlookimport.OutlookImport
import net.thunderbird.feature.mail.outlookimport.OutlookImportListener
import net.thunderbird.feature.mail.outlookimport.OutlookImportSource

internal class FakeOutlookImportSource : OutlookImportSource {
    var onOpenFile: () -> OutlookFile = { error("Unexpected call") }
    var onImport: suspend (OutlookImport, OutlookImportListener) -> Unit = { _, _ -> }
    var importedFiles = listOf<ImportedFile>()
    var space = Long.MAX_VALUE
    val releasedFiles = mutableListOf<String>()

    override suspend fun openFile(uri: String): OutlookFile = onOpenFile()

    override fun releaseFile(uri: String) {
        releasedFiles += uri
    }

    override suspend fun importMessages(
        accountId: AccountId,
        outlookImport: OutlookImport,
        listener: OutlookImportListener,
    ) = onImport(outlookImport, listener)

    override suspend fun getImportedFiles(accountId: AccountId): List<ImportedFile> = importedFiles

    override suspend fun deleteImportedFile(accountId: AccountId, fileId: String) {
        importedFiles = importedFiles.filterNot { it.id == fileId }
    }

    override fun getFreeSpace(): Long = space
}
