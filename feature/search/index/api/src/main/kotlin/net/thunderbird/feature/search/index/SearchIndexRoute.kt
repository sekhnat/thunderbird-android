package net.thunderbird.feature.search.index

import kotlinx.serialization.Serializable
import net.thunderbird.core.ui.navigation.Route

@Serializable
data object SearchIndexRoute : Route {
    const val BASE_PATH = "app://search/index"

    override val basePath: String = BASE_PATH

    override fun route(): String = basePath
}
