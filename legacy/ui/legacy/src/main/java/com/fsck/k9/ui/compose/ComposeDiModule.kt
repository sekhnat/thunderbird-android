package com.fsck.k9.ui.compose

import com.fsck.k9.activity.compose.picture.DefaultPictureStreams
import com.fsck.k9.activity.compose.picture.PictureStreams
import com.fsck.k9.activity.compose.picture.ui.PictureViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val composeDiModule = module {
    factory { IntentDataMapper() }
    factory<PictureStreams> { DefaultPictureStreams(context = get()) }
    viewModel { PictureViewModel(pictureProcessor = get(), pictureStreams = get()) }
}
