package net.thunderbird.feature.mail.messagefile.internal

import net.thunderbird.feature.mail.messagefile.MessageFileViewer
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureMailMessageFileDiModule = module {
    single<MessageFileViewer> { DefaultMessageFileViewer() }

    viewModel { (uri: String) -> MessageFileViewModel(uri = uri, source = get()) }
}
