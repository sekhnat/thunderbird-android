package net.thunderbird.feature.mail.outlookexport.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookexport.OutlookExportManager
import net.thunderbird.feature.mail.outlookexport.OutlookExportNavigation
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureMailOutlookExportDiModule = module {
    single<OutlookExportManager> {
        DefaultOutlookExportManager(
            source = get(),
            store = get(),
            scheduler = get(),
            logger = get(),
        )
    }

    single<OutlookExportNavigation> { DefaultOutlookExportNavigation() }

    viewModel { (accountId: AccountId) ->
        OutlookExportViewModel(accountId = accountId, manager = get(), source = get())
    }
}
