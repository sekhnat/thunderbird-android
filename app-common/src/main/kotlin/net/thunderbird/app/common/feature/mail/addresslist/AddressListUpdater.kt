package net.thunderbird.app.common.feature.mail.addresslist

import app.k9mail.legacy.message.controller.SimpleMessagingListener
import com.fsck.k9.controller.MessagingController
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.folder.FolderId

private const val TAG = "AddressListUpdater"

/** Starting the app and synchronizing are more important. */
private val START_DELAY = 10.seconds
private val CHANGE_DELAY = 3.seconds

/**
 * Keeps the [AddressList] up to date while the app is running.
 */
class AddressListUpdater(
    private val addressList: AddressList,
    private val messagingController: MessagingController,
    private val coroutineScope: CoroutineScope,
    private val logger: Logger,
) {
    private val updateJobs = ConcurrentHashMap<AccountId, Job>()

    private val messagingListener = object : SimpleMessagingListener() {
        override fun synchronizeMailboxFinished(accountId: AccountId, folderId: FolderId) = onChanged(accountId)

        override fun folderStatusChanged(accountId: AccountId, folderId: FolderId) = onChanged(accountId)
    }

    fun init() {
        messagingController.addListener(messagingListener)
        coroutineScope.launch {
            delay(START_DELAY)
            updateSafely { addressList.updateAll() }
        }
    }

    /**
     * Waits a moment, because there are usually several changes at the same time.
     */
    private fun onChanged(accountId: AccountId) {
        updateJobs.compute(accountId) { _, job ->
            job?.takeIf { it.isActive } ?: coroutineScope.launch {
                delay(CHANGE_DELAY)
                updateJobs.remove(accountId)
                updateSafely { addressList.update(accountId) }
            }
        }
    }

    /**
     * The account can be removed at any time. That must not crash the app.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun updateSafely(update: suspend () -> Unit) {
        try {
            update()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, e) { "Failed to update the address list" }
        }
    }
}
