package net.thunderbird.feature.settings.theme

import kotlinx.serialization.Serializable
import net.thunderbird.core.ui.navigation.Route

@Serializable
data object ThemeSettingsRoute : Route {
    const val BASE_PATH = "app://settings/themes"

    override val basePath: String = BASE_PATH

    override fun route(): String = basePath
}
