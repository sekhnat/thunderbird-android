package net.thunderbird.app.common.feature.mail.outlookexport

import net.thunderbird.library.outlook.pst.PstFileWriter

/**
 * Creates the folders of an account in an Outlook file, including the parent folders that don't contain messages.
 *
 * @param inboxName The name to use instead of the one from the server, which usually is "INBOX".
 */
internal class OutlookFolderTree(
    private val writer: PstFileWriter,
    private val delimiter: String,
    private val inboxPath: String?,
    private val inboxName: String,
) {
    private val folderIds = mutableMapOf<List<String>, Int>()

    /**
     * @param path The names of the parent folders and of the folder itself, separated by the delimiter.
     */
    fun getOrCreate(path: String): Int {
        val names = if (path == inboxPath) emptyList() else path.split(delimiter).filter { it.isNotBlank() }
        val rootName = names.firstOrNull() ?: path
        // The name of the inbox is the only one that isn't case-sensitive.
        val isBelowInbox = inboxPath != null && rootName.equals(inboxPath, ignoreCase = true)
        return getOrCreate(listOf(if (isBelowInbox) inboxPath else rootName) + names.drop(1))
    }

    private fun getOrCreate(names: List<String>): Int = folderIds.getOrPut(names) {
        val parentId = if (names.size == 1) null else getOrCreate(names.dropLast(1))
        val isInbox = names.singleOrNull() == inboxPath
        writer.addFolder(if (isInbox) inboxName else names.last(), parentId)
    }
}
