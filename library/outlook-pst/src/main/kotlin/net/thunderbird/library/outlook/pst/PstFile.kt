package net.thunderbird.library.outlook.pst

import java.io.Closeable
import java.nio.charset.Charset
import net.thunderbird.library.outlook.pst.internal.DefaultPstMessage
import net.thunderbird.library.outlook.pst.internal.FolderReader
import net.thunderbird.library.outlook.pst.internal.NodeDatabase
import net.thunderbird.library.outlook.pst.internal.PropertyList
import net.thunderbird.library.outlook.pst.internal.PstMessageStorage

private const val MESSAGE_STORE_NODE_ID = 0x21
private const val PROPERTY_RECORD_KEY = 0x0FF9

internal val DEFAULT_CHARSET: Charset = Charset.forName("windows-1252")

/**
 * A file containing the messages of Microsoft Outlook. This class can only be used by one thread at a time.
 *
 * Methods throw a [PstException] if the requested part of the file is damaged.
 */
class PstFile private constructor(
    private val source: PstSource,
    private val database: NodeDatabase,
    private val store: PropertyList,
) : Closeable {
    /**
     * Identifies the file, even if it was renamed or changed.
     */
    val id: ByteArray by lazy { store.getBinary(PROPERTY_RECORD_KEY) ?: ByteArray(0) }

    /**
     * Reads all folders the user can see in Outlook. Parent folders come before their subfolders.
     *
     * @param onDamagedFolder Called for each folder that couldn't be read.
     */
    fun readFolders(onDamagedFolder: (PstException) -> Unit = {}): List<PstFolder> {
        return FolderReader(database, store, DEFAULT_CHARSET, onDamagedFolder).readFolders()
    }

    fun readMessage(id: Int): PstMessage = DefaultPstMessage(
        PstMessageStorage(database, database.getNode(id)),
        DEFAULT_CHARSET,
    )

    override fun close() = source.close()

    companion object {
        /**
         * Opens a file. The [source] is closed together with the returned instance.
         */
        fun open(source: PstSource): PstFile {
            val database = NodeDatabase(source)
            return PstFile(source, database, PropertyList(database, database.getNode(MESSAGE_STORE_NODE_ID)))
        }
    }
}
