package net.thunderbird.app.common.feature.mail.messagefile

import net.thunderbird.app.common.feature.mail.outlookimport.OutlookMessageConverter
import net.thunderbird.feature.mail.messagefile.FolderChooser
import net.thunderbird.feature.mail.messagefile.MessageFileBody
import net.thunderbird.feature.mail.messagefile.MessageFileLauncher
import net.thunderbird.feature.mail.messagefile.MessageFileSource
import net.thunderbird.feature.mail.messagefile.internal.featureMailMessageFileDiModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

internal val mailMessageFileDiModule = module {
    includes(featureMailMessageFileDiModule)

    single { MessageFileStorage(context = androidContext(), coroutineScope = get(named("AppCoroutineScope"))) }

    single<MessageFileSource> {
        LegacyMessageFileSource(
            fileCopier = MessageFileCopier(androidContext().contentResolver, storage = get(), logger = get()),
            storage = get(),
            parser = MessageFileParser(messageConverter = OutlookMessageConverter(logger = get()), logger = get()),
            viewInfoExtractorFactory = get(),
            htmlSettingsProvider = get(),
            accountManager = get(),
            messageStoreManager = get(),
            saveMessageDataCreator = get(),
            messagingController = get(),
            coroutineScope = get(named("AppCoroutineScope")),
            logger = get(),
        )
    }
    single<OpenedMessages> { get<MessageFileSource>() as LegacyMessageFileSource }

    single<MessageFileBody> { LegacyMessageFileBody(openedMessages = get()) }
    single<FolderChooser> { LegacyFolderChooser() }
    single<MessageFileLauncher> { DefaultMessageFileLauncher(context = androidContext()) }
}
