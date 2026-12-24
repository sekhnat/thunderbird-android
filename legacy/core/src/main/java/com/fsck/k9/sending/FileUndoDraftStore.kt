package com.fsck.k9.sending

import app.k9mail.legacy.message.controller.MessageReference
import com.fsck.k9.mail.internet.MimeMessage
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.MessageId

private const val TAG = "FileUndoDraftStore"
private const val FORMAT_VERSION = 1

/**
 * Saves each draft to a file in a private folder of the app: some properties followed by the message.
 */
internal class FileUndoDraftStore(
    private val directory: File,
    private val logger: Logger,
) : UndoDraftStore {
    override fun save(accountId: AccountId, messageId: MessageId, draft: UndoDraft) {
        val file = getFile(accountId, messageId)
        checkNotNull(file.parentFile).mkdirs()
        DataOutputStream(file.outputStream().buffered()).use { output ->
            output.writeInt(FORMAT_VERSION)
            output.writeOptionalString(draft.plaintextSubject)
            output.writeOptionalString(draft.relatedMessage?.toIdentityString())
            output.writeOptionalString(draft.relatedFlag?.name)
            output.writeOptionalString(draft.changedFlag?.name)
            output.writeOptionalString(draft.message.flags.joinToString(separator = " ") { it.name })
            draft.message.writeTo(output)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    override fun load(accountId: AccountId, messageId: MessageId): UndoDraft? {
        val file = getFile(accountId, messageId)
        if (!file.exists()) return null

        return try {
            DataInputStream(file.inputStream().buffered()).use { it.readDraft() }
        } catch (e: Exception) {
            logger.error(TAG, e) { "Failed to read a draft" }
            null
        }
    }

    private fun DataInputStream.readDraft(): UndoDraft {
        check(readInt() == FORMAT_VERSION) { "Unknown format" }
        val plaintextSubject = readOptionalString()
        val relatedMessage = readOptionalString()?.let { MessageReference.parse(it) }
        val relatedFlag = readOptionalString()?.let { Flag.valueOf(it) }
        val changedFlag = readOptionalString()?.let { Flag.valueOf(it) }
        val messageFlags = readOptionalString().orEmpty().split(" ").filter { it.isNotEmpty() }.map { Flag.valueOf(it) }
        val message = MimeMessage.parseMimeMessage(this, false, logger)
        messageFlags.forEach { message.setFlag(it, true) }
        return UndoDraft(message, plaintextSubject, relatedMessage, relatedFlag, changedFlag)
    }

    override fun delete(accountId: AccountId, messageId: MessageId) {
        getFile(accountId, messageId).delete()
    }

    override fun deleteOthers(accountId: AccountId, messageIds: Set<MessageId>) {
        val filesToKeep = messageIds.map { getFile(accountId, it) }.toSet()
        getDirectory(accountId).listFiles().orEmpty().filterNot { it in filesToKeep }.forEach { it.delete() }
    }

    private fun getDirectory(accountId: AccountId) = File(directory, accountId.toString())

    private fun getFile(accountId: AccountId, messageId: MessageId) =
        File(getDirectory(accountId), messageId.toString())

    /** [DataOutputStream.writeUTF] is limited to 64 KiB. */
    private fun DataOutputStream.writeOptionalString(value: String?) {
        val bytes = value?.toByteArray()
        writeInt(bytes?.size ?: -1)
        bytes?.let { write(it) }
    }

    private fun DataInputStream.readOptionalString(): String? {
        val size = readInt()
        if (size < 0) return null
        return ByteArray(size).also { readFully(it) }.decodeToString()
    }
}
