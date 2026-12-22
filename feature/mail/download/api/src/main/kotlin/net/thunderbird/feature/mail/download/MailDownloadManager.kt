package net.thunderbird.feature.mail.download

import kotlinx.coroutines.flow.Flow
import net.thunderbird.feature.account.AccountId

/**
 * Downloads all messages of an account in the background. There is at most one download for each account.
 */
interface MailDownloadManager {
    /**
     * Emits the download of an account whenever it changes, or `null` if there is none.
     */
    fun observe(accountId: AccountId): Flow<MailDownload?>

    suspend fun start(accountId: AccountId, folders: List<MailDownload.Folder>, isMeteredNetworkAllowed: Boolean)

    suspend fun pause(accountId: AccountId)

    /**
     * Continues a download that was paused or stopped.
     */
    suspend fun resume(accountId: AccountId)

    /**
     * Stops the download and forgets about it. Messages that were downloaded are kept.
     */
    suspend fun cancel(accountId: AccountId)

    /**
     * Performs the download. This must only be called by the background job started by [MailDownloadScheduler].
     *
     * @return `false` if the job should be run again later.
     */
    suspend fun run(accountId: AccountId): Boolean
}
