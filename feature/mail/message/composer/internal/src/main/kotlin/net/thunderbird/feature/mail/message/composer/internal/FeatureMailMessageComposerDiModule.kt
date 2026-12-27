package net.thunderbird.feature.mail.message.composer.internal

import net.thunderbird.feature.mail.message.composer.attachment.MissingAttachmentDetector
import net.thunderbird.feature.mail.message.composer.dialog.SentFolderNotFoundConfirmationDialogFragmentFactory
import net.thunderbird.feature.mail.message.composer.html.MessageComposerHtmlSettingsProvider
import net.thunderbird.feature.mail.message.composer.internal.attachment.DefaultMissingAttachmentDetector
import net.thunderbird.feature.mail.message.composer.internal.dialog.DefaultSentFolderNotFoundConfirmationDialogFragmentFactory
import net.thunderbird.feature.mail.message.composer.internal.html.DefaultMessageComposerHtmlSettingsProvider
import net.thunderbird.feature.mail.message.composer.internal.picture.DefaultPictureProcessor
import net.thunderbird.feature.mail.message.composer.internal.richtext.DefaultRichTextEditorFactory
import net.thunderbird.feature.mail.message.composer.internal.richtext.DefaultRichTextHtmlConverter
import net.thunderbird.feature.mail.message.composer.internal.signature.DefaultHtmlSignatureSanitizer
import net.thunderbird.feature.mail.message.composer.internal.table.ui.TableEditorViewModel
import net.thunderbird.feature.mail.message.composer.picture.PictureProcessor
import net.thunderbird.feature.mail.message.composer.richtext.RichTextEditorFactory
import net.thunderbird.feature.mail.message.composer.richtext.RichTextHtmlConverter
import net.thunderbird.feature.mail.message.composer.signature.HtmlSignatureSanitizer
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureMailMessageComposerDiModule = module {
    factory<SentFolderNotFoundConfirmationDialogFragmentFactory> {
        DefaultSentFolderNotFoundConfirmationDialogFragmentFactory()
    }
    factory<MessageComposerHtmlSettingsProvider> {
        DefaultMessageComposerHtmlSettingsProvider(themeManager = get(), themeColorsProvider = get())
    }
    single<MissingAttachmentDetector> { DefaultMissingAttachmentDetector() }
    single<HtmlSignatureSanitizer> { DefaultHtmlSignatureSanitizer() }
    single<PictureProcessor> { DefaultPictureProcessor(context = get(), logger = get()) }
    viewModel { TableEditorViewModel(savedStateHandle = get()) }
    single<RichTextHtmlConverter> { DefaultRichTextHtmlConverter() }
    factory<RichTextEditorFactory> {
        DefaultRichTextEditorFactory(
            converter = get(),
            themeProvider = get(),
        )
    }
}
