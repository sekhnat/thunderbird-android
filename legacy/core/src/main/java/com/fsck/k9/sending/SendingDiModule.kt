package com.fsck.k9.sending

import java.io.File
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

internal val sendingDiModule = module {
    single<Outbox> {
        ControllerOutbox(
            messagingController = get(),
            localStoreProvider = get(),
            outboxFolderManager = get(),
            accountManager = get(),
        )
    }

    single<UndoDraftStore> {
        FileUndoDraftStore(directory = File(androidContext().filesDir, "unsent"), logger = get())
    }

    single<SendConditions> {
        DefaultSendConditions(connectivityManager = get(), generalSettingsManager = get())
    }

    single {
        MessageSender(
            outbox = get(),
            undoDraftStore = get(),
            scheduler = get(),
            notifier = get(),
            conditions = get(),
            clock = get(),
            coroutineScope = get(named("AppCoroutineScope")),
            logger = get(),
        )
    }
}
