package net.thunderbird.app.common.feature.mail

import com.fsck.k9.backends.ImapBackendFactory
import com.fsck.k9.mailstore.DefaultSpecialFolderUpdaterFactory
import net.thunderbird.app.common.feature.mail.addresslist.mailAddressListDiModule
import net.thunderbird.app.common.feature.mail.download.mailDownloadDiModule
import net.thunderbird.app.common.feature.mail.message.mailMessageDiModule
import net.thunderbird.app.common.feature.mail.messagefile.mailMessageFileDiModule
import net.thunderbird.app.common.feature.mail.outlookexport.mailOutlookExportDiModule
import net.thunderbird.app.common.feature.mail.outlookimport.mailOutlookImportDiModule
import net.thunderbird.app.common.feature.mail.sending.mailSendingDiModule
import net.thunderbird.backend.api.folder.RemoteFolderCreator
import net.thunderbird.backend.imap.DefaultImapRemoteFolderCreatorFactory
import net.thunderbird.backend.imap.ImapRemoteFolderCreatorFactory
import net.thunderbird.feature.mail.folder.api.SpecialFolderUpdater
import org.koin.core.qualifier.named
import org.koin.dsl.module

internal val appCommonFeatureMailDiModule = module {

    includes(mailAddressListDiModule)
    includes(mailDownloadDiModule)
    includes(mailMessageDiModule)
    includes(mailMessageFileDiModule)
    includes(mailOutlookExportDiModule)
    includes(mailOutlookImportDiModule)
    includes(mailSendingDiModule)

    factory<SpecialFolderUpdater.Factory> {
        DefaultSpecialFolderUpdaterFactory(
            accountManager = get(),
            remoteFolderQueryRepository = get(),
            folderDetailsRepository = get(),
            specialFolderSelectionStrategy = get(),
            coroutineScope = get(named("AppCoroutineScope")),
            logger = get(),
        )
    }

    single<ImapRemoteFolderCreatorFactory> {
        DefaultImapRemoteFolderCreatorFactory(
            logger = get(),
            backendFactory = get<ImapBackendFactory>(),
        )
    }

    single<RemoteFolderCreator.Factory> {
        RemoteFolderCreatorResolver(
            accountManager = get(),
            imapFactory = get(),
        )
    }
}
