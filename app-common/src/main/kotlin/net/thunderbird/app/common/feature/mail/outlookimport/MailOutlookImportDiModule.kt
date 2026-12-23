package net.thunderbird.app.common.feature.mail.outlookimport

import androidx.work.WorkerParameters
import net.thunderbird.app.common.R
import net.thunderbird.feature.mail.outlookimport.OutlookImportScheduler
import net.thunderbird.feature.mail.outlookimport.OutlookImportSource
import net.thunderbird.feature.mail.outlookimport.OutlookImportStore
import net.thunderbird.feature.mail.outlookimport.internal.featureMailOutlookImportDiModule
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

internal val mailOutlookImportDiModule = module {
    includes(featureMailOutlookImportDiModule)

    single<OutlookImportSource> {
        LegacyOutlookImportSource(
            context = androidContext(),
            fileReader = OutlookFileReader(contentResolver = androidContext().contentResolver, logger = get()),
            folders = OutlookFolders(
                messageStoreManager = get(),
                accountManager = get(),
                getRootName = { androidContext().getString(R.string.outlook_import_root_folder_name) },
            ),
            messageConverter = OutlookMessageConverter(logger = get()),
            messageStoreManager = get(),
            saveMessageDataCreator = get(),
            localMessageUidPrefixProvider = get(),
            logger = get(),
        )
    }

    single<OutlookImportStore> { LegacyOutlookImportStore(messageStoreManager = get()) }

    single<OutlookImportScheduler> { WorkManagerOutlookImportScheduler(workManager = get()) }

    factory {
        OutlookImportNotificationController(
            context = androidContext(),
            notificationManager = get(),
            notificationChannelManager = get(),
            resourceProvider = get(),
            accountManager = get(),
        )
    }

    factory { (parameters: WorkerParameters) ->
        OutlookImportWorker(
            manager = get(),
            notificationController = get(),
            accountManager = get(),
            addressList = get(),
            logger = get(),
            context = androidContext(),
            parameters = parameters,
        )
    }
}
