package net.thunderbird.feature.mail.outlookimport.internal.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookimport.internal.R
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Effect
import net.thunderbird.feature.mail.outlookimport.internal.ui.OutlookImportContract.Event
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** There is no common MIME type for the files, so the user can choose any file. */
private val MIME_TYPES = arrayOf("*/*")

@Composable
internal fun OutlookImportScreen(
    accountId: AccountId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OutlookImportContract.ViewModel = koinViewModel<OutlookImportViewModel> {
        parametersOf(accountId)
    },
) {
    val fileChooser = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) viewModel.event(Event.OnFileChosen(uri.toString()))
    }
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            Effect.ChooseFile -> fileChooser.launch(MIME_TYPES)
            Effect.NavigateBack -> onBack()
        }
    }

    BackHandler { dispatch(Event.OnBackClick) }

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.outlook_import_title),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        OutlookImportContent(
            state = state.value,
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }
}
