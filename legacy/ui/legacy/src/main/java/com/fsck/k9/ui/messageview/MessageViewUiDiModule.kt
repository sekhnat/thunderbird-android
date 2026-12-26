package com.fsck.k9.ui.messageview

import android.content.Context
import androidx.work.WorkerParameters
import com.fsck.k9.ui.messageview.sweep.ui.SweepViewModel
import java.io.File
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
    single<EmlExportStore> {
        FileEmlExportStore(directory = File(get<Context>().noBackupFilesDir, "eml_exports"), logger = get())
    }
    single<EmlExportScheduler> { WorkManagerEmlExportScheduler(workManager = get()) }
    single<FolderAccess> {
        PersistedFolderAccess(
            contentResolver = get<Context>().contentResolver,
            downloadSettingsPreferenceManager = get(),
            logger = get(),
        )
    }
    single {
        EmlExportManager(
            exporter = get(),
            store = get(),
            scheduler = get(),
            folderAccess = get(),
            logger = get(),
        )
    }
    factory {
        EmlExportNotificationController(
            context = get(),
            notificationManager = get(),
            notificationChannelManager = get(),
            resourceProvider = get(),
        )
    }
    factory { (parameters: WorkerParameters) ->
        val resources = get<Context>().resources
        EmlExportWorker(
            manager = get(),
            notificationController = get(),
            messages = EmlExportMessages(resources, SaveResultMessages(resources, fileSaver = get())),
            logger = get(),
            context = get(),
            parameters = parameters,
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
