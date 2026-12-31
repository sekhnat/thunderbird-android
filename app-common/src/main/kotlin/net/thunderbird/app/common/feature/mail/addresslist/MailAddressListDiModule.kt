package net.thunderbird.app.common.feature.mail.addresslist

import net.thunderbird.feature.mail.addresslist.AddressSource
import net.thunderbird.feature.mail.addresslist.internal.featureMailAddressListDiModule
import org.koin.core.qualifier.named
import org.koin.dsl.module

internal val mailAddressListDiModule = module {
    includes(featureMailAddressListDiModule)

    single<AddressSource> {
        LegacyAddressSource(
            accountManager = get(),
            localStoreProvider = get(),
            logger = get(),
        )
    }

    single {
        AddressListUpdater(
            addressList = get(),
            messagingController = get(),
            coroutineScope = get(named("AppCoroutineScope")),
            logger = get(),
        )
    }
}
