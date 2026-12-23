package net.thunderbird.feature.mail.download.internal

import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.MailDownloadManager
import net.thunderbird.feature.mail.download.MailDownloadNavigation
import net.thunderbird.feature.mail.download.MessageCompleter
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureMailDownloadDiModule = module {
    single<MailDownloadManager> {
        DefaultMailDownloadManager(
            source = get(),
            store = get(),
            scheduler = get(),
            logger = get(),
        )
    }

    single<MessageCompleter> {
        DefaultMessageCompleter(
            source = get(),
            store = get(),
            logger = get(),
        )
    }

    single<MailDownloadNavigation> { DefaultMailDownloadNavigation() }

    viewModel { (accountId: AccountId) ->
        MailDownloadViewModel(
            accountId = accountId,
            manager = get(),
            source = get(),
            logger = get(),
        )
    }
}
