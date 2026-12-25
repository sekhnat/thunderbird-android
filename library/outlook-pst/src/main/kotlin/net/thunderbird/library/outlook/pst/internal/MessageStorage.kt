package net.thunderbird.library.outlook.pst.internal

import java.io.InputStream
import java.nio.charset.Charset

/**
 * Some properties of an object. Those that have an unexpected type are treated as if they didn't exist.
 */
internal interface PropertyRow {
    fun getInt(id: Int): Int?

    /**
     * @param charset Used if the string isn't stored as Unicode.
     */
    fun getString(id: Int, charset: Charset): String?
}

/**
 * All properties of an object.
 */
internal interface ObjectProperties : PropertyRow {
    fun getType(id: Int): Int?

    fun getTime(id: Int): Long?

    fun getBinary(id: Int): ByteArray?

    fun openStream(id: Int): InputStream?
}

/**
 * The parts of a message. The properties are the same in all kinds of Outlook files, but they are stored differently.
 */
internal interface MessageStorage {
    val properties: ObjectProperties

    fun forEachRecipient(action: (PropertyRow) -> Unit)

    fun readAttachments(): List<AttachmentStorage>
}

internal interface AttachmentStorage {
    val properties: ObjectProperties

    /** Returns an object of another program, like an embedded spreadsheet. */
    fun openObject(): InputStream?

    fun readMessage(): MessageStorage?
}
