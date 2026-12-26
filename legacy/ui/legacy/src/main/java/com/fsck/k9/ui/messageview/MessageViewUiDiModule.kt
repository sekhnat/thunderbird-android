package com.fsck.k9.ui.messageview

import com.fsck.k9.ui.messageview.sweep.ui.SweepViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val messageViewUiDiModule = module {
    single { LastSelectedFolderStore() }
    single<EmlMessageSource> {
        LocalEmlMessageSource(localStoreProvider = get(), localMessageUidPrefixProvider = get(), logger = get())
    }
    factory {
        EmlExporter(
            messageSource = get(),
            messageCompletionSource = get(),
            messageExporter = get(),
            fileNameSuggester = get(),
            fileSaver = get(),
            clock = get(),
            logger = get(),
        )
    }
    viewModel { SweepViewModel(messageSweeper = get(), clock = get()) }
    factory {
        createMessageViewRecipientFormatter(
            contactNameProvider = get(),
            resources = get(),
            messageListPreferencesManager = get(),
        )
    }
}
