package net.thunderbird.feature.mail.download.internal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.download.internal.R
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Effect
import net.thunderbird.feature.mail.download.internal.ui.MailDownloadContract.Event
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun MailDownloadScreen(
    accountId: AccountId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MailDownloadContract.ViewModel = koinViewModel<MailDownloadViewModel> {
        parametersOf(accountId)
    },
) {
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            Effect.NavigateBack -> onBack()
        }
    }

    BackHandler { dispatch(Event.OnBackClick) }

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.mail_download_title),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        MailDownloadContent(
            state = state.value,
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }
}
