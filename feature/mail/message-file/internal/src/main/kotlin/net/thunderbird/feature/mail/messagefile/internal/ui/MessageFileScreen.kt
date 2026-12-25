package net.thunderbird.feature.mail.messagefile.internal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.organism.snackbar.SnackbarHost
import net.thunderbird.components.ui.bolt.organism.snackbar.SnackbarHostState
import net.thunderbird.components.ui.bolt.organism.snackbar.rememberSnackbarHostState
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.mail.messagefile.FolderChooser
import net.thunderbird.feature.mail.messagefile.MessageFileBody
import net.thunderbird.feature.mail.messagefile.internal.R
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.CopyResult
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Effect
import net.thunderbird.feature.mail.messagefile.internal.ui.MessageFileContract.Event
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun MessageFileScreen(
    uri: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MessageFileContract.ViewModel = koinViewModel<MessageFileViewModel> { parametersOf(uri) },
    body: MessageFileBody = koinInject(),
    folderChooser: FolderChooser = koinInject(),
) {
    val folderLauncher = rememberLauncherForActivityResult(remember { folderChooser.createContract() }) { folder ->
        if (folder != null) viewModel.event(Event.OnFolderChosen(folder))
    }
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            is Effect.ChooseFolder -> folderLauncher.launch(effect.accountId)
        }
    }
    val snackbarHostState = rememberSnackbarHostState()
    CopyResultMessage(state.value.copyResult, snackbarHostState, onShow = { dispatch(Event.OnCopyResultShown) })

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.message_file_title),
                onBackClick = onBack,
                actions = {
                    ButtonText(
                        text = stringResource(R.string.message_file_copy_action),
                        onClick = { dispatch(Event.OnCopyClick) },
                        enabled = state.value.canCopy,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier,
    ) { contentPadding ->
        MessageFileContent(
            state = state.value,
            body = body,
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }
}

@Composable
private fun CopyResultMessage(result: CopyResult?, snackbarHostState: SnackbarHostState, onShow: () -> Unit) {
    val resources = LocalResources.current
    LaunchedEffect(result) {
        if (result != null) {
            val text = if (result.isSuccessful) R.string.message_file_copied else R.string.message_file_copy_failed
            snackbarHostState.showSnackbar(resources.getString(text, result.folderName))
            onShow()
        }
    }
}
