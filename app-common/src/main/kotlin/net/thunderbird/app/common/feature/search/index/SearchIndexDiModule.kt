package net.thunderbird.app.common.feature.search.index

import androidx.work.WorkerParameters
import net.thunderbird.feature.search.index.SearchIndexScheduler
import net.thunderbird.feature.search.index.SearchIndexSource
import net.thunderbird.feature.search.index.internal.featureSearchIndexDiModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

internal val searchIndexDiModule = module {
    includes(featureSearchIndexDiModule)

    single<SearchIndexSource> {
        LegacySearchIndexSource(
            accountManager = get(),
            messageStoreManager = get(),
            messagingController = get(),
            saveMessageDataCreator = get(),
            logger = get(),
        )
    }

    single<SearchIndexScheduler> { WorkManagerSearchIndexScheduler(workManager = get()) }

    single {
        SearchIndexStarter(
            manager = get(),
            coroutineScope = get(named("AppCoroutineScope")),
        )
    }

    factory {
        SearchIndexNotificationController(
            context = androidContext(),
            notificationChannelManager = get(),
            resourceProvider = get(),
        )
    }

    factory { (parameters: WorkerParameters) ->
        SearchIndexWorker(
            manager = get(),
            notificationController = get(),
            logger = get(),
            context = androidContext(),
            parameters = parameters,
        )
    }
}
