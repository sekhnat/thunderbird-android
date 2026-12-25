package net.thunderbird.app.common.feature.mail.messagefile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.fsck.k9.ui.messageview.MessageFileView
import net.thunderbird.feature.mail.messagefile.MessageFile
import net.thunderbird.feature.mail.messagefile.MessageFileBody

internal class LegacyMessageFileBody(private val openedMessages: OpenedMessages) : MessageFileBody {
    @Composable
    override fun Content(file: MessageFile, modifier: Modifier) {
        val viewInfo = remember(file) { openedMessages.getViewInfo(file) } ?: return
        MessageFileView(messageViewInfo = viewInfo, modifier = modifier)
    }
}
