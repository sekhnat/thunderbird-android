package net.thunderbird.feature.mail.addresslist.internal

import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.AddressListNavigation
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureMailAddressListDiModule = module {
    single<AddressList> {
        DefaultAddressList(
            database = AddressDatabase(androidContext()),
            source = get(),
            clock = get(),
        )
    }

    single<AddressListNavigation> { DefaultAddressListNavigation() }

    viewModel { AddressListViewModel(addressList = get()) }
}
