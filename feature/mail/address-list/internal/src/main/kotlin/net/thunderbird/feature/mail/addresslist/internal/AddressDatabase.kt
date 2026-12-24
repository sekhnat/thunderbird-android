package net.thunderbird.feature.mail.addresslist.internal

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.addresslist.KnownAddress

private const val DATABASE_NAME = "address_list.db"
private const val DATABASE_VERSION = 2

/** Addresses of all accounts, without the ones the user has removed. */
private const val IS_NOT_REMOVED = "address NOT IN (SELECT address FROM removed_addresses)"

private const val SETTING_IS_DISABLED = "is_disabled"
private const val SETTING_CLEARED_AT = "cleared_at"

/**
 * Stores the collected addresses. It only contains data that can be collected again.
 */
@Suppress("TooManyFunctions")
internal class AddressDatabase(
    context: Context,
    name: String? = DATABASE_NAME,
) : SQLiteOpenHelper(context, name, null, DATABASE_VERSION) {
    var isEnabled: Boolean
        get() = readSetting(SETTING_IS_DISABLED) == 0L
        set(value) = writeSetting(SETTING_IS_DISABLED, if (value) 0L else 1L)

    /** Messages that are not newer than this are ignored. */
    var clearedAt: Long
        get() = readSetting(SETTING_CLEARED_AT)
        set(value) = writeSetting(SETTING_CLEARED_AT, value)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE addresses (
              account_id TEXT NOT NULL,
              address TEXT NOT NULL COLLATE NOCASE,
              name TEXT,
              search_text TEXT NOT NULL,
              sent_count INTEGER NOT NULL,
              received_count INTEGER NOT NULL,
              last_used INTEGER NOT NULL,
              is_automated INTEGER NOT NULL,
              PRIMARY KEY (account_id, address)
            )
            """,
        )
        db.execSQL(
            """
            CREATE TABLE accounts (
              account_id TEXT NOT NULL PRIMARY KEY,
              last_message_id INTEGER NOT NULL,
              last_complete_update INTEGER NOT NULL
            )
            """,
        )
        db.execSQL("CREATE TABLE settings (name TEXT NOT NULL PRIMARY KEY, value INTEGER NOT NULL)")
        createRemovedAddressesTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createRemovedAddressesTable(db)
    }

    private fun createRemovedAddressesTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE removed_addresses (address TEXT NOT NULL PRIMARY KEY COLLATE NOCASE)")
    }

    /**
     * Finds the addresses that contain all [terms]. People the user has written to come first, automated senders last.
     *
     * @param maxResults `null` to find all.
     */
    fun search(terms: List<String>, maxResults: Int?, includeAutomated: Boolean = true): List<KnownAddress> {
        val conditions = terms.map { "search_text LIKE ? ESCAPE '\\'" } +
            listOfNotNull(IS_NOT_REMOVED, "NOT is_automated".takeUnless { includeAutomated })
        val selection = conditions.joinToString(" AND ")
        val arguments = terms.map { "%" + it.replace(Regex("[\\\\%_]")) { match -> "\\" + match.value } + "%" }
        return readableDatabase.rawQuery(
            """
            SELECT address, name, MAX(last_used) AS last_used
            FROM addresses
            WHERE $selection
            GROUP BY address
            ORDER BY is_automated, SUM(sent_count) DESC, SUM(received_count) DESC, last_used DESC
            ${maxResults?.let { "LIMIT $it" }.orEmpty()}
            """,
            arguments.toTypedArray(),
        ).use { cursor ->
            List(cursor.count) {
                cursor.moveToNext()
                KnownAddress(address = cursor.getString(0), name = cursor.getString(1))
            }
        }
    }

    fun countAddresses(): Int {
        return readNumber("SELECT COUNT(DISTINCT address) FROM addresses WHERE $IS_NOT_REMOVED")?.toInt() ?: 0
    }

    /**
     * Hides an address. It stays in the list, because it would be collected again otherwise.
     */
    fun remove(address: String) {
        val values = ContentValues().apply { put("address", address) }
        writableDatabase.insertWithOnConflict("removed_addresses", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun restoreRemovedAddresses() {
        writableDatabase.delete("removed_addresses", null, null)
    }

    /**
     * The ID of the last message that was looked at, or `0` if there is none.
     */
    fun getLastMessageId(accountId: AccountId): Long {
        return readNumber("SELECT last_message_id FROM accounts WHERE account_id = ?", accountId.toString()) ?: 0
    }

    fun getLastCompleteUpdate(accountId: AccountId): Long {
        return readNumber("SELECT last_complete_update FROM accounts WHERE account_id = ?", accountId.toString()) ?: 0
    }

    /**
     * Saves the result of an update.
     *
     * @param completeUpdateTime The current time if [usages] is based on all messages, otherwise `null`. Because
     *   messages could have been removed since then, the counts are never decreased.
     */
    fun save(accountId: AccountId, usages: Collection<AddressUsage>, lastMessageId: Long, completeUpdateTime: Long?) {
        writableDatabase.transaction {
            usages.forEach { usage ->
                val savedUsage = readUsage(accountId, usage.address)
                val newUsage = when {
                    savedUsage == null -> usage

                    completeUpdateTime == null -> savedUsage + usage

                    else -> (savedUsage + usage).copy(
                        sentCount = maxOf(savedUsage.sentCount, usage.sentCount),
                        receivedCount = maxOf(savedUsage.receivedCount, usage.receivedCount),
                    )
                }
                if (newUsage != savedUsage) writeUsage(accountId, newUsage)
            }
            val values = ContentValues().apply {
                put("account_id", accountId.toString())
                put("last_message_id", lastMessageId)
                put("last_complete_update", completeUpdateTime ?: getLastCompleteUpdate(accountId))
            }
            insertWithOnConflict("accounts", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun clear() {
        writableDatabase.transaction {
            delete("addresses", null, null)
            delete("accounts", null, null)
        }
    }

    fun removeAccount(accountId: AccountId) {
        writableDatabase.transaction {
            delete("addresses", "account_id = ?", arrayOf(accountId.toString()))
            delete("accounts", "account_id = ?", arrayOf(accountId.toString()))
        }
    }

    private fun SQLiteDatabase.readUsage(accountId: AccountId, address: String): AddressUsage? {
        return rawQuery(
            """
            SELECT address, name, sent_count, received_count, last_used
            FROM addresses
            WHERE account_id = ? AND address = ?
            """,
            arrayOf(accountId.toString(), address),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                AddressUsage(
                    address = cursor.getString(0),
                    name = cursor.getString(1),
                    sentCount = cursor.getInt(cursor.getColumnIndexOrThrow("sent_count")),
                    receivedCount = cursor.getInt(cursor.getColumnIndexOrThrow("received_count")),
                    lastUsed = cursor.getLong(cursor.getColumnIndexOrThrow("last_used")),
                )
            } else {
                null
            }
        }
    }

    private fun SQLiteDatabase.writeUsage(accountId: AccountId, usage: AddressUsage) {
        val values = ContentValues().apply {
            put("account_id", accountId.toString())
            put("address", usage.address)
            put("name", usage.name)
            put("search_text", usage.searchText)
            put("sent_count", usage.sentCount)
            put("received_count", usage.receivedCount)
            put("last_used", usage.lastUsed)
            put("is_automated", usage.isAutomated)
        }
        insertWithOnConflict("addresses", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun readSetting(name: String): Long = readNumber("SELECT value FROM settings WHERE name = ?", name) ?: 0

    private fun writeSetting(name: String, value: Long) {
        val values = ContentValues().apply {
            put("name", name)
            put("value", value)
        }
        writableDatabase.insertWithOnConflict("settings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun readNumber(sql: String, vararg arguments: String): Long? {
        return readableDatabase.rawQuery(sql, arguments).use { if (it.moveToFirst()) it.getLong(0) else null }
    }
}
