package net.thunderbird.feature.mail.addresslist

import kotlinx.serialization.Serializable
import net.thunderbird.core.ui.navigation.Route

@Serializable
data object AddressListRoute : Route {
    const val BASE_PATH = "app://mail/address_list"

    override val basePath: String = BASE_PATH

    override fun route(): String = basePath
}
