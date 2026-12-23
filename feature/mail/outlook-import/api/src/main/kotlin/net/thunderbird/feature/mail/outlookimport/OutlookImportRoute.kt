package net.thunderbird.feature.mail.outlookimport

import kotlinx.serialization.Serializable
import net.thunderbird.core.ui.navigation.Route

@Serializable
data class OutlookImportRoute(val accountId: String) : Route {
    override val basePath: String = BASE_PATH

    override fun route(): String = "$basePath/$accountId"

    companion object {
        const val BASE_PATH = "app://mail/outlook-import"
    }
}
