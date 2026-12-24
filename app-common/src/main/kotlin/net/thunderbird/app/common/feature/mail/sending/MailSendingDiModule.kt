package net.thunderbird.app.common.feature.mail.sending

import androidx.work.WorkerParameters
import com.fsck.k9.sending.SendScheduler
import com.fsck.k9.sending.UnsentMessageNotifier
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

internal val mailSendingDiModule = module {
    single<SendScheduler> { WorkManagerSendScheduler(workManager = get()) }

    single<UnsentMessageNotifier> {
        AndroidUnsentMessageNotifier(
            context = androidContext(),
            notificationManager = get(),
            notificationChannelManager = get(),
            notificationActionCreator = get(),
            resourceProvider = get(),
            outboxFolderManager = get(),
            clock = get(),
        )
    }

    factory { (parameters: WorkerParameters) ->
        SendWorker(
            messageSender = get(),
            context = androidContext(),
            parameters = parameters,
        )
    }
}
