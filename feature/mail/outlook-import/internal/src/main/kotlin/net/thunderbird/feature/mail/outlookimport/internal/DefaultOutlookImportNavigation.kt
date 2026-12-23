package net.thunderbird.feature.mail.outlookimport.internal

import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import net.thunderbird.core.ui.navigation.deepLinkComposable
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.outlookimport.OutlookImportNavigation
import net.thunderbird.feature.mail.outlookimport.OutlookImportRoute
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportScreen

internal class DefaultOutlookImportNavigation : OutlookImportNavigation {
    override fun registerRoutes(
        navGraphBuilder: NavGraphBuilder,
        onBack: () -> Unit,
        onFinish: (OutlookImportRoute) -> Unit,
    ) {
        with(navGraphBuilder) {
            deepLinkComposable<OutlookImportRoute>(basePath = OutlookImportRoute.BASE_PATH) { backStackEntry ->
                val route = backStackEntry.toRoute<OutlookImportRoute>()
                OutlookImportScreen(accountId = AccountIdFactory.of(route.accountId), onBack = onBack)
            }
        }
    }
}
