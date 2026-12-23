package net.thunderbird.app.common.feature.mail.addresslist

import android.database.Cursor
import com.fsck.k9.mail.Address
import com.fsck.k9.mailstore.LocalStoreProvider
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressSource
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.MessageAddresses
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.LegacyFolderIdFactory

/** Reserved for addresses that don't exist. Used for messages that only contain the name of a person. */
private const val INVALID_DOMAIN = ".invalid"
private val RECIPIENT_COLUMNS = listOf("to_list", "cc_list", "bcc_list")

/**
 * Reads addresses from the message database of an account.
 */
internal class LegacyAddressSource(
    private val accountManager: LegacyAccountManager,
    private val localStoreProvider: LocalStoreProvider,
) : AddressSource {
    override fun getAccountIds(): List<AccountId> = accountManager.findAll().map { it.id }

    override fun getOwnAddresses(): Set<String> {
        return accountManager.findAll()
            .flatMap { account -> account.identities.mapNotNull { it.email } + account.email }
            .toSet()
    }

    override fun readMessages(accountId: AccountId, afterMessageId: Long, maxCount: Int): List<MessageAddresses> {
        val account = accountManager.findById(accountId) ?: return emptyList()
        val database = localStoreProvider.getInstance(accountId).database
        val ignoredFolderIds = account.ignoredFolderIds.joinToString { LegacyFolderIdFactory.toLegacyId(it).toString() }
        return database.execute(false) { db ->
            db.rawQuery(
                """
                SELECT id, date, sender_list, reply_to_list, to_list, cc_list, bcc_list
                FROM messages
                WHERE id > ? AND empty = 0 AND deleted = 0 AND folder_id NOT IN ($ignoredFolderIds)
                ORDER BY id
                LIMIT ?
                """,
                arrayOf(afterMessageId.toString(), maxCount.toString()),
            ).use { cursor ->
                List(cursor.count) {
                    cursor.moveToNext()
                    MessageAddresses(
                        messageId = cursor.getLong(0),
                        date = cursor.getLong(1),
                        senders = cursor.readAddresses("sender_list"),
                        replyTo = cursor.readAddresses("reply_to_list"),
                        recipients = RECIPIENT_COLUMNS.flatMap { cursor.readAddresses(it) },
                    )
                }
            }
        }
    }

    private val LegacyAccount.ignoredFolderIds: List<FolderId>
        get() = listOfNotNull(spamFolderId, trashFolderId, draftsFolderId)

    private fun Cursor.readAddresses(columnName: String): List<KnownAddress> {
        return Address.unpack(getString(getColumnIndexOrThrow(columnName))).mapNotNull { address ->
            address.address?.takeUnless { it.endsWith(INVALID_DOMAIN, ignoreCase = true) }
                ?.let { KnownAddress(it, address.personal) }
        }
    }
}
