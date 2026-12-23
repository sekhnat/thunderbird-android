package net.thunderbird.feature.mail.download.internal

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.IncompleteMessage
import net.thunderbird.feature.mail.download.MessageCompletionStore

private const val TAG = "CompletionAttempts"

/** The server or the app can't handle the message. That is unlikely to change. */
internal const val MAX_FAILURES = 3

/** The connection was lost or the app was closed. That is common, but must not go on forever for a huge message. */
internal const val MAX_INTERRUPTIONS = 10

/**
 * Remembers unsuccessful attempts to complete a message, so they are not repeated endlessly.
 */
internal class CompletionAttempts(
    private val accountId: AccountId,
    private val store: MessageCompletionStore,
    private val logger: Logger,
) {
    private val attempts = load().associateBy { it.message }.toMutableMap()

    fun hasAttempt(message: IncompleteMessage): Boolean = message in attempts

    fun isAllowed(message: IncompleteMessage): Boolean {
        val attempt = attempts[message] ?: return true
        return attempt.failureCount < MAX_FAILURES && attempt.interruptionCount < MAX_INTERRUPTIONS
    }

    /**
     * This counts as interruption unless the message turns out to be complete or broken.
     */
    fun onStarted(
        message: IncompleteMessage,
    ) = update(message) { it.copy(interruptionCount = it.interruptionCount + 1) }

    fun onFailed(message: IncompleteMessage) = update(message) {
        it.copy(failureCount = it.failureCount + 1, interruptionCount = it.interruptionCount - 1)
    }

    /**
     * Forgets about messages that were completed or removed.
     */
    fun retainAll(messages: Collection<IncompleteMessage>) {
        if (attempts.keys.retainAll(messages.toSet())) save()
    }

    private fun update(message: IncompleteMessage, transform: (Attempt) -> Attempt) {
        attempts[message] = transform(attempts[message] ?: Attempt(message))
        save()
    }

    private fun load(): List<Attempt> {
        return try {
            store.load(accountId)?.let { Json.decodeFromString<List<Attempt>>(it) }.orEmpty()
        } catch (e: SerializationException) {
            logger.error(TAG, e) { "Failed to read the attempts" }
            emptyList()
        }
    }

    private fun save() {
        store.save(accountId, attempts.values.toList().ifEmpty { null }?.let { Json.encodeToString(it) })
    }

    @Serializable
    private data class Attempt(
        val message: IncompleteMessage,
        val failureCount: Int = 0,
        val interruptionCount: Int = 0,
    )
}
