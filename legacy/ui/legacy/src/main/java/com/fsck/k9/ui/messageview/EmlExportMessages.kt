package com.fsck.k9.ui.messageview

import android.content.res.Resources
import com.fsck.k9.ui.R
import net.thunderbird.core.file.SaveLocation
import net.thunderbird.core.file.SavedFile

/**
 * Creates the messages that tell the user about the result of an export.
 */
internal class EmlExportMessages(
    private val resources: Resources,
    private val saveResultMessages: SaveResultMessages,
) {
    /**
     * @return One or more messages. Display them one by one in toasts, because these are limited to two lines.
     */
    suspend fun getSummary(result: EmlExportResult, location: SaveLocation): List<String> {
        val savedFileName = result.savedFileName
        val savedMessage = if (savedFileName != null && result.failedCount == 0) {
            saveResultMessages.getMessage(SavedFile(savedFileName), location)
        } else {
            saveResultMessages.getMessage(SaveAllResult(result.savedCount, result.failedCount), location)
        }
        return listOfNotNull(savedMessage, getIncompleteMessage(result))
    }

    /**
     * @return An empty list if everything was exported.
     */
    fun getProblems(result: EmlExportResult): List<String> {
        val failedCount = result.failedCount
        val failedMessage = if (failedCount > 0) saveResultMessages.getFailedMessage(failedCount) else null
        return listOfNotNull(failedMessage, getIncompleteMessage(result))
    }

    private fun getIncompleteMessage(result: EmlExportResult): String? {
        val count = result.incompleteCount
        return if (count == 0) null else resources.getQuantityString(R.plurals.eml_export_incomplete, count, count)
    }
}
