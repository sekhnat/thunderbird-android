package net.thunderbird.app.common.feature.mail.outlookexport

import androidx.work.WorkerParameters
import com.fsck.k9.mail.internet.MessageExtractor
import net.thunderbird.app.common.R
import net.thunderbird.feature.mail.outlookexport.OutlookExportScheduler
import net.thunderbird.feature.mail.outlookexport.OutlookExportSource
import net.thunderbird.feature.mail.outlookexport.OutlookExportStore
import net.thunderbird.feature.mail.outlookexport.internal.featureMailOutlookExportDiModule
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

internal val mailOutlookExportDiModule = module {
    includes(featureMailOutlookExportDiModule)

    single<OutlookExportSource> {
        LegacyOutlookExportSource(
            contentResolver = androidContext().contentResolver,
            accountManager = get(),
            messageStoreManager = get(),
            localStoreProvider = get(),
            outboxFolderManager = get(),
            messageCompleter = MissingPartsDownloader(
                messageStoreManager = get(),
                completionSource = get(),
                logger = get(),
            ),
            messageExtractor = get<MessageExtractor>(),
            getInboxName = { androidContext().getString(R.string.outlook_export_inbox_name) },
            logger = get(),
        )
    }

    single<OutlookExportStore> { LegacyOutlookExportStore(messageStoreManager = get()) }

    single<OutlookExportScheduler> { WorkManagerOutlookExportScheduler(workManager = get()) }

    factory {
        OutlookExportNotificationController(
            context = androidContext(),
            notificationManager = get(),
            notificationChannelManager = get(),
            resourceProvider = get(),
            accountManager = get(),
        )
    }

    factory { (parameters: WorkerParameters) ->
        OutlookExportWorker(
            manager = get(),
            notificationController = get(),
            accountManager = get(),
            logger = get(),
            context = androidContext(),
            parameters = parameters,
        )
    }
}
