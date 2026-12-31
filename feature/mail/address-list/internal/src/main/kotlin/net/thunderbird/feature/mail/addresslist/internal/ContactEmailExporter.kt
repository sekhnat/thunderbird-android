package net.thunderbird.feature.mail.addresslist.internal

import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.days
import net.thunderbird.core.file.sanitizeFileName
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.AddressSource
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.MessageAddresses

private const val BATCH_SIZE = 500
private const val FILE_EXTENSION = ".eml"

/** Signatures don't change often. */
private val MAX_AGE_DIFFERENCE = 365.days

/**
 * Writes one email of each person to an archive, e.g. to read their signatures.
 *
 * @param temporaryDirectory Emails are written here first, so the archive doesn't contain incomplete ones.
 */
internal class ContactEmailExporter(
    private val source: AddressSource,
    private val temporaryDirectory: File,
) {
    /**
     * Writes a ZIP file with one `.eml` file for each address that has sent an email. The files are named after the
     * addresses. Closes [outputStream].
     *
     * @return The number of emails.
     */
    fun export(
        addresses: List<KnownAddress>,
        outputStream: OutputStream,
        onProgress: (AddressExportProgress) -> Unit,
    ): Int {
        val emails = findEmails(addresses)
        val fileNames = mutableSetOf<String>()
        ZipOutputStream(outputStream).use { archive ->
            emails.forEachIndexed { index, (address, email) ->
                onProgress(AddressExportProgress(processedCount = index, totalCount = emails.size))
                archive.add(address, email, fileNames)
            }
        }
        return fileNames.size
    }

    private fun ZipOutputStream.add(address: String, email: Email, fileNames: MutableSet<String>) {
        val file = File.createTempFile("contact", FILE_EXTENSION, temporaryDirectory)
        try {
            val isWritten = file.outputStream().buffered().use {
                source.writeMessage(email.accountId, email.messageId, it)
            }
            if (isWritten) {
                putNextEntry(ZipEntry(createFileName(address, fileNames)).apply { time = email.date })
                file.inputStream().use { it.copyTo(this) }
                closeEntry()
            }
        } finally {
            file.delete()
        }
    }

    /**
     * Many file systems ignore the case, and different addresses can become the same name.
     */
    private fun createFileName(address: String, fileNames: MutableSet<String>): String {
        val names = sequenceOf(address) + generateSequence(2) { it + 1 }.map { "$address ($it)" }
        return names.map { sanitizeFileName(it.lowercase(Locale.ROOT) + FILE_EXTENSION) }.first(fileNames::add)
    }

    private fun findEmails(addresses: List<KnownAddress>): List<Pair<String, Email>> {
        val candidates = addresses.associateTo(LinkedHashMap()) { it.address.toKey() to Candidates() }
        source.getAccountIds().forEach { accountId ->
            forEachMessage(accountId) { message ->
                val email = Email(accountId, message.messageId, message.date)
                message.senders.forEach { candidates[it.address.toKey()]?.add(email, message.hasAttachments) }
            }
        }
        return candidates.mapNotNull { (address, addressCandidates) -> addressCandidates.best?.let { address to it } }
    }

    private fun forEachMessage(accountId: AccountId, block: (MessageAddresses) -> Unit) {
        var lastMessageId = 0L
        do {
            val messages = source.readMessages(accountId, afterMessageId = lastMessageId, maxCount = BATCH_SIZE)
            messages.forEach(block)
            lastMessageId = messages.lastOrNull()?.messageId ?: lastMessageId
        } while (messages.size == BATCH_SIZE)
    }

    private fun String.toKey() = trim().lowercase(Locale.ROOT)

    private data class Email(val accountId: AccountId, val messageId: Long, val date: Long)

    /**
     * Prefers the latest email. One without attachments is used if it isn't much older, to keep the archive small.
     */
    private class Candidates {
        private var latest: Email? = null
        private var latestWithoutAttachments: Email? = null

        val best: Email?
            get() {
                val latest = latest ?: return null
                return latestWithoutAttachments
                    ?.takeIf { latest.date - it.date <= MAX_AGE_DIFFERENCE.inWholeMilliseconds }
                    ?: latest
            }

        fun add(email: Email, hasAttachments: Boolean) {
            latest = latest.orLater(email)
            if (!hasAttachments) latestWithoutAttachments = latestWithoutAttachments.orLater(email)
        }

        private fun Email?.orLater(other: Email) = if (this == null || other.date >= date) other else this
    }
}
