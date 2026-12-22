package net.thunderbird.feature.mail.addresslist.internal

import androidx.navigation.NavGraphBuilder
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.mail.addresslist.AddressListNavigation
import net.thunderbird.feature.mail.addresslist.AddressListRoute
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListScreen

internal class DefaultAddressListNavigation : AddressListNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (AddressListRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<AddressListRoute>(basePath = AddressListRoute.BASE_PATH) {
                AddressListScreen(onBack = onBack)
            }
        }
    }
}
