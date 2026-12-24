package net.thunderbird.core.preference.display.inboxSettings

import net.thunderbird.core.preference.PreferenceManager

enum class DisplayInboxSettingKey(val value: String) {

    GroupMessagesByDate("groupMessagesByDate"),
    MessageListSenderAboveSubject("messageListSenderAboveSubject"),
    ShowComposeButtonOnMessageList("showComposeButtonOnMessageList"),
    ShowFilterButtons("showFilterButtons"),
    ShowMessageListStars("messageListStars"),
    ShowStarCount("showStarredCount"),
    ShowUnifiedInbox("showUnifiedInbox"),
    ThreadViewEnabled("isThreadedViewEnabled"),
}

interface DisplayInboxSettingsPreferenceManager : PreferenceManager<DisplayInboxSettings>
