package net.thunderbird.app.common.feature.mail.download

import androidx.work.WorkerParameters
import net.thunderbird.feature.mail.download.MailDownloadScheduler
import net.thunderbird.feature.mail.download.MailDownloadSource
import net.thunderbird.feature.mail.download.MailDownloadStore
import net.thunderbird.feature.mail.download.internal.featureMailDownloadDiModule
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

internal val mailDownloadDiModule = module {
    includes(featureMailDownloadDiModule)

    single<MailDownloadSource> {
        LegacyMailDownloadSource(
            context = androidContext(),
            messageStoreManager = get(),
            backendManager = get(),
            accountManager = get(),
        )
    }

    single<MailDownloadStore> { LegacyMailDownloadStore(messageStoreManager = get()) }

    single<MailDownloadScheduler> { WorkManagerMailDownloadScheduler(workManager = get()) }

    factory {
        MailDownloadNotificationController(
            context = androidContext(),
            notificationManager = get(),
            notificationChannelManager = get(),
            resourceProvider = get(),
            accountManager = get(),
        )
    }

    factory { (parameters: WorkerParameters) ->
        MailDownloadWorker(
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
