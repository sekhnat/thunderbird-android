package net.thunderbird.feature.mail.message.list.color

import kotlinx.serialization.Serializable
import net.thunderbird.core.ui.navigation.Route

@Serializable
data object MessageColorRulesRoute : Route {
    const val BASE_PATH = "app://message/list/colors"

    override val basePath: String = BASE_PATH

    override fun route(): String = basePath
}
