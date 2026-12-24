package com.fsck.k9.mailstore

import android.content.ContentValues
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import net.thunderbird.core.android.common.database.getIntOrThrow
import net.thunderbird.core.android.common.database.getLongOrThrow
import net.thunderbird.core.android.common.database.getStringOrNull
import net.thunderbird.core.android.common.database.getStringOrThrow
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.message.LegacyMessageIdFactory
import net.thunderbird.feature.mail.message.MessageId

@Suppress("TooManyFunctions")
class OutboxStateRepository(
    private val database: LockableDatabase,
    private val clock: Clock,
    private val accountId: AccountId,
) {

    fun getOutboxState(messageId: MessageId): OutboxState {
        val legacyMessageId = messageId.toLegacyId()
        return database.execute(false) { db ->
            db.query(
                TABLE_NAME,
                COLUMNS,
                "$COLUMN_MESSAGE_ID = ?",
                arrayOf(legacyMessageId.toString()),
                null,
                null,
                null,
            ).use { cursor ->
                if (!cursor.moveToFirst()) {
                    throw IllegalStateException("No outbox_state entry for message with id $messageId")
                }

                val sendStateString = cursor.getStringOrThrow(COLUMN_SEND_STATE)
                val numberOfSendAttempts = cursor.getIntOrThrow(COLUMN_NUMBER_OF_SEND_ATTEMPTS)
                val sendErrorTimestamp = cursor.getLongOrThrow(COLUMN_ERROR_TIMESTAMP)
                val sendError = cursor.getStringOrNull(COLUMN_ERROR)

                val sendState = SendState.fromDatabaseName(sendStateString)
                val isWaiting = isWaiting(cursor.getLongOrThrow(COLUMN_SEND_AT))

                OutboxState(sendState, numberOfSendAttempts, sendError, sendErrorTimestamp, isWaiting)
            }
        }
    }

    /**
     * @param sendAt The earliest time to send the message, or `null` to send it as soon as possible.
     */
    @JvmOverloads
    fun initializeOutboxState(messageId: MessageId, sendAt: Instant? = null) {
        val legacyMessageId = messageId.toLegacyId()
        database.execute(false) { db ->
            val contentValues = ContentValues().apply {
                put(COLUMN_MESSAGE_ID, legacyMessageId)
                put(COLUMN_SEND_STATE, SendState.READY.databaseName)
                put(COLUMN_SEND_AT, sendAt?.toEpochMilliseconds() ?: SEND_NOW)
            }

            db.insert(TABLE_NAME, null, contentValues)
        }
    }

    /**
     * Makes sure that a waiting message is not sent, not even later.
     *
     * @return `false` if the message is no longer waiting. It could already be on its way.
     */
    fun hold(messageId: MessageId): Boolean {
        val legacyMessageId = messageId.toLegacyId()
        val now = clock.now().toEpochMilliseconds()
        return database.execute(false) { db ->
            val contentValues = ContentValues().apply { put(COLUMN_SEND_AT, HOLD) }
            val updatedRows = db.update(
                TABLE_NAME,
                contentValues,
                "$COLUMN_MESSAGE_ID = ? AND $WAITING_CONDITION",
                arrayOf(legacyMessageId.toString()) + getWaitingArguments(now),
            )
            updatedRows > 0
        }
    }

    /**
     * Allows to send a message right away. Does nothing if the message is held.
     */
    fun stopWaiting(messageId: MessageId) {
        val legacyMessageId = messageId.toLegacyId()
        database.execute(false) { db ->
            db.update(
                TABLE_NAME,
                ContentValues().apply { put(COLUMN_SEND_AT, SEND_NOW) },
                "$COLUMN_MESSAGE_ID = ? AND $COLUMN_SEND_AT != $HOLD",
                arrayOf(legacyMessageId.toString()),
            )
        }
    }

    /**
     * Allows to send all messages right away, even those that are held.
     */
    fun stopWaiting() {
        database.execute(false) { db ->
            db.update(TABLE_NAME, ContentValues().apply { put(COLUMN_SEND_AT, SEND_NOW) }, null, null)
        }
    }

    /**
     * Returns the messages that wait to be sent, without those that are held.
     */
    fun getWaitingMessages(): Map<MessageId, Instant> {
        val now = clock.now().toEpochMilliseconds()
        return database.execute(false) { db ->
            db.query(
                TABLE_NAME,
                arrayOf(COLUMN_MESSAGE_ID, COLUMN_SEND_AT),
                "$WAITING_CONDITION AND $COLUMN_SEND_AT != $HOLD",
                getWaitingArguments(now),
                null,
                null,
                COLUMN_SEND_AT,
            ).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        val messageId = LegacyMessageIdFactory.of(accountId.value, cursor.getLong(0))
                        put(messageId, Instant.fromEpochMilliseconds(cursor.getLong(1)))
                    }
                }
            }
        }
    }

    /**
     * The number of messages that must not be sent yet, including those that are held.
     */
    fun getWaitingMessageCount(): Int {
        val now = clock.now().toEpochMilliseconds()
        return database.execute(false) { db ->
            db.query(TABLE_NAME, arrayOf("COUNT(*)"), WAITING_CONDITION, getWaitingArguments(now), null, null, null)
                .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        }
    }

    /**
     * If the clock of the device was changed, a message must not wait forever.
     */
    private fun isWaiting(sendAt: Long): Boolean {
        val now = clock.now().toEpochMilliseconds()
        return sendAt == HOLD || sendAt > now && sendAt <= now + MAX_WAITING_TIME
    }

    private fun getWaitingArguments(now: Long) = arrayOf(now.toString(), (now + MAX_WAITING_TIME).toString())

    fun removeOutboxState(messageId: MessageId) {
        val legacyMessageId = messageId.toLegacyId()
        database.execute(false) { db ->
            db.delete(TABLE_NAME, "$COLUMN_MESSAGE_ID = ?", arrayOf(legacyMessageId.toString()))
        }
    }

    fun incrementSendAttempts(messageId: MessageId) {
        val legacyMessageId = messageId.toLegacyId()
        database.execute(false) { db ->
            db.execSQL(
                "UPDATE $TABLE_NAME " +
                    "SET $COLUMN_NUMBER_OF_SEND_ATTEMPTS = $COLUMN_NUMBER_OF_SEND_ATTEMPTS + 1 " +
                    "WHERE $COLUMN_MESSAGE_ID = ?",
                arrayOf(legacyMessageId.toString()),
            )
        }
    }

    fun decrementSendAttempts(messageId: MessageId) {
        val legacyMessageId = messageId.toLegacyId()
        database.execute(false) { db ->
            db.execSQL(
                "UPDATE $TABLE_NAME " +
                    "SET $COLUMN_NUMBER_OF_SEND_ATTEMPTS = $COLUMN_NUMBER_OF_SEND_ATTEMPTS - 1 " +
                    "WHERE $COLUMN_MESSAGE_ID = ?",
                arrayOf(legacyMessageId.toString()),
            )
        }
    }

    fun setSendAttemptError(messageId: MessageId, errorMessage: String) {
        val legacyMessageId = messageId.toLegacyId()
        val sendErrorTimestamp = clock.now().toEpochMilliseconds()

        database.execute(false) { db ->
            val contentValues = ContentValues().apply {
                put(COLUMN_SEND_STATE, SendState.ERROR.databaseName)
                put(COLUMN_ERROR_TIMESTAMP, sendErrorTimestamp)
                put(COLUMN_ERROR, errorMessage)
            }

            db.update(TABLE_NAME, contentValues, "$COLUMN_MESSAGE_ID = ?", arrayOf(legacyMessageId.toString()))
        }
    }

    fun setSendAttemptsExceeded(messageId: MessageId) {
        val legacyMessageId = messageId.toLegacyId()
        val sendErrorTimestamp = clock.now().toEpochMilliseconds()

        database.execute(false) { db ->
            val contentValues = ContentValues().apply {
                put(COLUMN_SEND_STATE, SendState.RETRIES_EXCEEDED.databaseName)
                put(COLUMN_ERROR_TIMESTAMP, sendErrorTimestamp)
                putNull(COLUMN_ERROR)
            }

            db.update(TABLE_NAME, contentValues, "$COLUMN_MESSAGE_ID = ?", arrayOf(legacyMessageId.toString()))
        }
    }

    private fun MessageId.toLegacyId(): Long {
        require(LegacyMessageIdFactory.isLegacy(this)) { "Message ID is not backed by legacy storage" }
        require(LegacyMessageIdFactory.belongsToAccount(this, accountId.value)) {
            "Message ID does not belong to this account"
        }
        return LegacyMessageIdFactory.toLegacyId(this)
    }

    companion object {
        private const val TABLE_NAME = "outbox_state"
        private const val COLUMN_MESSAGE_ID = "message_id"
        private const val COLUMN_SEND_STATE = "send_state"
        private const val COLUMN_NUMBER_OF_SEND_ATTEMPTS = "number_of_send_attempts"
        private const val COLUMN_ERROR_TIMESTAMP = "error_timestamp"
        private const val COLUMN_ERROR = "error"
        private const val COLUMN_SEND_AT = "send_at"

        private const val SEND_NOW = 0L
        private const val HOLD = Long.MAX_VALUE
        private val MAX_WAITING_TIME = 1.hours.inWholeMilliseconds

        // The arguments are bound as text. Without the cast, SQLite would only compare the types.
        private const val WAITING_CONDITION = "($COLUMN_SEND_AT = $HOLD OR " +
            "$COLUMN_SEND_AT > CAST(? AS INTEGER) AND $COLUMN_SEND_AT <= CAST(? AS INTEGER))"

        private val COLUMNS = arrayOf(
            COLUMN_SEND_STATE,
            COLUMN_NUMBER_OF_SEND_ATTEMPTS,
            COLUMN_ERROR_TIMESTAMP,
            COLUMN_ERROR,
            COLUMN_SEND_AT,
        )
    }
}
