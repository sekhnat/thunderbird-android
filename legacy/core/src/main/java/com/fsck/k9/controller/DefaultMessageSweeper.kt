package com.fsck.k9.controller

import app.k9mail.legacy.mailstore.MessageListRepository
import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.mail.Address
import com.fsck.k9.mailstore.MessageColumns
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.message.list.LocalDeleteOperationDecider
import net.thunderbird.feature.search.legacy.SearchConditionTreeNode
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.api.SearchAttribute
import net.thunderbird.feature.search.legacy.api.SearchCondition
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause

internal class DefaultMessageSweeper(
    private val messageListRepository: MessageListRepository,
    private val messagingController: MessagingController,
    private val localDeleteOperationDecider: LocalDeleteOperationDecider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MessageSweeper {
    override suspend fun findMessages(
        accountId: AccountId,
        folderId: FolderId,
        senderAddress: String,
    ): SweepableMessages = withContext(ioDispatcher) {
        SweepableMessages(
            messages = queryMessages(accountId, folderId, senderAddress),
            isMovable = messagingController.isMoveCapable(accountId),
            isDeletedPermanently = localDeleteOperationDecider.isDeleteImmediately(accountId, folderId),
        )
    }

    private fun queryMessages(
        accountId: AccountId,
        folderId: FolderId,
        senderAddress: String,
    ): List<SweepableMessage> {
        val conditions = SearchConditionTreeNode.Builder(
            SearchCondition(MessageSearchField.FOLDER, SearchAttribute.EQUALS, folderId.toString()),
        ).and(
            SearchCondition(MessageSearchField.SENDER, SearchAttribute.CONTAINS, senderAddress),
        ).build()
        val whereClause = SqlWhereClause.Builder().withConditions(conditions).build()

        return messageListRepository.getMessages<SweepableMessage?>(
            accountId = accountId,
            selection = whereClause.selection,
            selectionArgs = whereClause.selectionArgs.toTypedArray(),
            sortOrder = "${MessageColumns.DATE} DESC, ${MessageColumns.ID} DESC",
        ) { message ->
            // The database also finds names and addresses that only contain the address
            if (message.fromAddresses.containsExactAddress(senderAddress)) {
                val reference = MessageReference(accountId, folderId, message.messageServerId)
                SweepableMessage(
                    reference = reference,
                    date = Instant.fromEpochMilliseconds(message.messageDate),
                    isMovable = messagingController.isMoveCapable(reference),
                )
            } else {
                null
            }
        }.filterNotNull()
    }
}

internal fun List<Address>.containsExactAddress(address: String): Boolean {
    return any { it.address.equals(address, ignoreCase = true) }
}
