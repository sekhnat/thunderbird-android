package com.fsck.k9.activity.setup

import app.k9mail.feature.launcher.FeatureLauncherExternalContract
import com.fsck.k9.activity.account.identity.LegacyIdentitySignatureWebViewConfigurator
import com.fsck.k9.activity.account.identity.SignatureFormatter
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val setUpDiModule = module {
    factory {
        LegacyIdentitySignatureWebViewConfigurator(
            webViewConfigProvider = get(),
            displayHtmlUiFactory = get(),
            htmlSignatureSanitizer = get(),
        )
    }
    factory { SignatureFormatter(converter = get()) }
    viewModel { (accountId: String) ->
        AccountSetupCompositionViewModel(
            legacyAccountManager = get(),
            accountUuid = accountId,
            resources = get(),
            emailAddressValidator = get(),
            legacyIdentitySignatureWebViewConfigurator = get(),
            signatureFormatter = get(),
            featureFlagProvider = get(),
        )
    }

    single<FeatureLauncherExternalContract.AccountSetupCompositionLauncher> {
        DefaultAccountSetupCompositionLauncher()
    }
}
