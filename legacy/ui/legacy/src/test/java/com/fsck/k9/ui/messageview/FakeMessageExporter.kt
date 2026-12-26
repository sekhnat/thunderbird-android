package com.fsck.k9.ui.messageview

import com.eygraber.uri.Uri
import net.thunderbird.components.core.outcome.Outcome
import net.thunderbird.feature.mail.message.export.MessageExportError
import net.thunderbird.feature.mail.message.export.MessageExportResult
import net.thunderbird.feature.mail.message.export.MessageExporter

internal class FakeMessageExporter : MessageExporter {
    val sources = mutableListOf<Uri>()
    val destinations = mutableListOf<Uri>()
    val failingSources = mutableSetOf<Uri>()
    var exception: Exception? = null
    var onExport: suspend () -> Unit = {}

    override suspend fun export(sourceUri: Uri, destinationUri: Uri): MessageExportResult {
        exception?.let { throw it }
        onExport()
        sources += sourceUri
        destinations += destinationUri
        return if (sourceUri in failingSources) {
            Outcome.Failure(MessageExportError.Io())
        } else {
            Outcome.Success(Unit)
        }
    }
}
