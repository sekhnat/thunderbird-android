package net.thunderbird.feature.mail.outlookexport.internal

import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.outlookexport.OutlookExportNavigation
import net.thunderbird.feature.mail.outlookexport.OutlookExportRoute
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportScreen

internal class DefaultOutlookExportNavigation : OutlookExportNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (OutlookExportRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<OutlookExportRoute>(basePath = OutlookExportRoute.BASE_PATH) { backStackEntry ->
                val route = backStackEntry.toRoute<OutlookExportRoute>()
                OutlookExportScreen(
                    accountId = AccountIdFactory.of(route.accountId),
                    onBack = onBack,
                    onDownloadAllClick = { onFinish(route) },
                )
            }
        }
    }
}
