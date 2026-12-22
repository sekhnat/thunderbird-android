package net.thunderbird.feature.mail.download.internal

import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.download.MailDownloadNavigation
import net.thunderbird.feature.mail.download.MailDownloadRoute
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadScreen

internal class DefaultMailDownloadNavigation : MailDownloadNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (MailDownloadRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<MailDownloadRoute>(basePath = MailDownloadRoute.BASE_PATH) { backStackEntry ->
                val route = backStackEntry.toRoute<MailDownloadRoute>()
                MailDownloadScreen(accountId = AccountIdFactory.of(route.accountId), onBack = onBack)
            }
        }
    }
}
