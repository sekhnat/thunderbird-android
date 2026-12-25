package net.thunderbird.feature.mail.outlookexport.internal.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.outlookexport.internal.R
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Effect
import net.thunderbird.feature.mail.outlookexport.internal.ui.OutlookExportContract.Event
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A more specific type would make some apps add another extension to the name. */
private const val MIME_TYPE = "application/octet-stream"

@Composable
internal fun OutlookExportScreen(
    accountId: AccountId,
    onBack: () -> Unit,
    onDownloadAllClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OutlookExportContract.ViewModel = koinViewModel<OutlookExportViewModel> {
        parametersOf(accountId)
    },
) {
    val context = LocalContext.current
    val fileChooser = rememberLauncherForActivityResult(CreateDocument(MIME_TYPE)) { uri ->
        if (uri != null) viewModel.event(Event.OnFileChosen(uri.toString()))
    }
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            is Effect.ChooseFile -> try {
                fileChooser.launch(effect.suggestedName)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.outlook_export_no_file_manager, Toast.LENGTH_LONG).show()
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { dispatch(Event.OnResume) }

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.outlook_export_title),
                onBackClick = onBack,
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        OutlookExportContent(
            state = state.value,
            onEvent = dispatch,
            onDownloadAllClick = onDownloadAllClick,
            contentPadding = contentPadding,
        )
    }
}
