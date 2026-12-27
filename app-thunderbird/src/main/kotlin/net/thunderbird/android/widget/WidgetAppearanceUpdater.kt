package net.thunderbird.android.widget

import app.k9mail.feature.widget.message.list.MessageListWidgetManager
import app.k9mail.feature.widget.unread.UnreadWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import net.thunderbird.core.ui.theme.manager.ThemeManager

/**
 * Updates the widgets when the user chooses a different theme.
 */
internal class WidgetAppearanceUpdater(
    private val themeManager: ThemeManager,
    private val messageListWidgetManager: MessageListWidgetManager,
    private val unreadWidgetUpdater: UnreadWidgetUpdater,
    private val appCoroutineScope: CoroutineScope,
) {
    fun init() {
        themeManager.appearanceFlow
            .drop(1) // The widgets already use the initial value
            .onEach {
                messageListWidgetManager.updateAppearance()
                unreadWidgetUpdater.updateAll()
            }
            .launchIn(appCoroutineScope)
    }
}
