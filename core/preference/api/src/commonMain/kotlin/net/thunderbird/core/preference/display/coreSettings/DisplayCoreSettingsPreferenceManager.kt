package net.thunderbird.core.preference.display.coreSettings

import net.thunderbird.core.preference.PreferenceManager

enum class DisplayCoreSettingKey(val value: String) {

    FixedMessageViewTheme("fixedMessageViewTheme"),
    MessageViewTheme("messageViewTheme"),
    MessageComposeTheme("messageComposeTheme"),
    AppLanguage("language"),
    SplitViewMode("splitViewMode"),
    Theme("theme"),
    ColorTheme("colorTheme"),
    CustomThemeColor("customThemeColor"),
    CornerStyle("cornerStyle"),
    AppFont("appFont"),
}

interface DisplayCoreSettingsPreferenceManager : PreferenceManager<DisplayCoreSettings>
