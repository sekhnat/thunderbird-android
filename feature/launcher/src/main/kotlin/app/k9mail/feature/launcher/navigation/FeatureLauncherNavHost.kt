package app.k9mail.feature.launcher.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import app.k9mail.feature.account.edit.navigation.AccountEditNavigation
import app.k9mail.feature.account.setup.navigation.AccountSetupNavigation
import app.k9mail.feature.account.setup.navigation.AccountSetupRoute
import app.k9mail.feature.launcher.FeatureLauncherActivity
import app.k9mail.feature.launcher.FeatureLauncherExternalContract.AccountManageIdentitiesLauncher
import app.k9mail.feature.launcher.FeatureLauncherExternalContract.AccountSetupCompositionLauncher
import app.k9mail.feature.launcher.FeatureLauncherExternalContract.MessageListLauncher
import app.k9mail.feature.launcher.FeatureLauncherTarget
import app.k9mail.feature.onboarding.main.navigation.OnboardingNavigation
import app.k9mail.feature.onboarding.main.navigation.OnboardingRoute
import net.thunderbird.core.featureflag.navigation.RemoteFeatureFlagNavigation
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.account.settings.api.AccountSettingsNavigation
import net.thunderbird.feature.account.settings.api.AccountSettingsRoute
import net.thunderbird.feature.debug.settings.navigation.SecretDebugSettingsNavigation
import net.thunderbird.feature.debug.settings.navigation.SecretDebugSettingsRoute
import net.thunderbird.feature.mail.addresslist.AddressListNavigation
import net.thunderbird.feature.mail.download.MailDownloadNavigation
import net.thunderbird.feature.mail.message.list.color.MessageColorRulesNavigation
import net.thunderbird.feature.mail.outlookexport.OutlookExportNavigation
import net.thunderbird.feature.mail.outlookimport.OutlookImportNavigation
import net.thunderbird.feature.navigation.changelog.api.ChangelogNavigation
import net.thunderbird.feature.search.index.SearchIndexNavigation
import net.thunderbird.feature.settings.theme.ThemeSettingsNavigation
import org.koin.compose.koinInject

@Suppress("LongMethod")
@Composable
fun FeatureLauncherNavHost(
    navController: NavHostController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    messageListLauncher: MessageListLauncher = koinInject(),
    accountSetupCompositionLauncher: AccountSetupCompositionLauncher = koinInject(),
    accountManageIdentitiesLauncher: AccountManageIdentitiesLauncher = koinInject(),
    accountEditNavigation: AccountEditNavigation = koinInject(),
    accountSettingsNavigation: AccountSettingsNavigation = koinInject(),
    accountSetupNavigation: AccountSetupNavigation = koinInject(),
    onboardingNavigation: OnboardingNavigation = koinInject(),
    secretDebugSettingsNavigation: SecretDebugSettingsNavigation = koinInject(),
    changelogNavigation: ChangelogNavigation = koinInject(),
    remoteFeatureFlagNavigation: RemoteFeatureFlagNavigation = koinInject(),
    mailDownloadNavigation: MailDownloadNavigation = koinInject(),
    outlookExportNavigation: OutlookExportNavigation = koinInject(),
    outlookImportNavigation: OutlookImportNavigation = koinInject(),
    addressListNavigation: AddressListNavigation = koinInject(),
    messageColorRulesNavigation: MessageColorRulesNavigation = koinInject(),
    searchIndexNavigation: SearchIndexNavigation = koinInject(),
    themeSettingsNavigation: ThemeSettingsNavigation = koinInject(),
) {
    val activity = LocalActivity.current as ComponentActivity

    NavHost(
        navController = navController,
        startDestination = OnboardingRoute.Onboarding(),
        modifier = modifier,
    ) {
        changelogNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )
        onboardingNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = {
                when (it) {
                    is OnboardingRoute.Onboarding -> {
                        messageListLauncher.launch(it.accountId)
                        activity.finish()
                    }
                }
            },
        )

        accountSetupNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = {
                when (it) {
                    is AccountSetupRoute.AccountSetup -> {
                        messageListLauncher.launch(it.accountId)
                    }
                }
            },
        )

        accountEditNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { activity.finish() },
        )

        accountSettingsNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = {
                when (it) {
                    is AccountSettingsRoute.CompositionSettings -> {
                        accountSetupCompositionLauncher.launch(activity, it.accountId)
                        activity.finish()
                    }

                    is AccountSettingsRoute.ManageIdentities -> {
                        accountManageIdentitiesLauncher.launch(activity, it.accountId)
                        activity.finish()
                    }

                    else -> onBack()
                }
            },
        )

        addressListNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )

        mailDownloadNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )

        outlookExportNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { route ->
                val accountId = AccountIdFactory.of(route.accountId)
                FeatureLauncherActivity.launch(activity, FeatureLauncherTarget.MailDownload(accountId))
            },
        )

        outlookImportNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )

        messageColorRulesNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )

        searchIndexNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )

        themeSettingsNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { onBack() },
        )

        secretDebugSettingsNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { route ->
                when (route.tab) {
                    SecretDebugSettingsRoute.Tab.Notification -> onBack()
                    SecretDebugSettingsRoute.Tab.FeatureFlag -> messageListLauncher.launch(accountUuid = null)
                }
            },
        )

        remoteFeatureFlagNavigation.registerRoutes(
            navGraphBuilder = this,
            onBack = onBack,
            onFinish = { route ->
                navController.navigate(
                    route = SecretDebugSettingsRoute(tab = SecretDebugSettingsRoute.Tab.FeatureFlag),
                )
            },
        )
    }
}
