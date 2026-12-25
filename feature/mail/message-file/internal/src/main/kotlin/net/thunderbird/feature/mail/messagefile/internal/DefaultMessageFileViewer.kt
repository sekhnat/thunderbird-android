package net.thunderbird.feature.mail.messagefile.internal

import androidx.compose.runtime.Composable
import net.thunderbird.feature.mail.messagefile.MessageFileViewer
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileScreen

internal class DefaultMessageFileViewer : MessageFileViewer {
    @Composable
    override fun Content(uri: String, onClose: () -> Unit) {
        MessageFileScreen(uri = uri, onBack = onClose)
    }
}
