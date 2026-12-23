package net.thunderbird.feature.mail.outlookimport.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.OutlookImportManager
import net.thunderbird.feature.mail.outlookimport.OutlookImportNavigation
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureMailOutlookImportDiModule = module {
    single<OutlookImportManager> {
        DefaultOutlookImportManager(
            source = get(),
            store = get(),
            scheduler = get(),
            logger = get(),
        )
    }

    single<OutlookImportNavigation> { DefaultOutlookImportNavigation() }

    viewModel { (accountId: AccountId) ->
        OutlookImportViewModel(
            accountId = accountId,
            manager = get(),
            source = get(),
            logger = get(),
        )
    }
}
