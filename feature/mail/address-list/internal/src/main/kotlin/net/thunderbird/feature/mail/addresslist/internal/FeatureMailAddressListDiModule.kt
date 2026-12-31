package net.thunderbird.feature.mail.addresslist.internal

import net.thunderbird.feature.mail.addresslist.AddressList
import net.thunderbird.feature.mail.addresslist.AddressListNavigation
import net.thunderbird.feature.mail.addresslist.AddressPicker
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressBrowserViewModel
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

    single<AddressExporter> {
        DefaultAddressExporter(
            addressList = get(),
            contactEmailExporter = ContactEmailExporter(source = get(), temporaryDirectory = androidContext().cacheDir),
            fileSystemManager = get(),
            logger = get(),
        )
    }

    single<AddressListNavigation> { DefaultAddressListNavigation() }
    single<AddressPicker> { DefaultAddressPicker() }

    viewModel { AddressListViewModel(addressList = get(), addressExporter = get(), clock = get()) }
    viewModel { AddressBrowserViewModel(addressList = get()) }
}
