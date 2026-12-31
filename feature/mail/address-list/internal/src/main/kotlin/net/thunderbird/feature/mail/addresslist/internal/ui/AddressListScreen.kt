package net.thunderbird.feature.mail.addresslist.internal.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.organism.snackbar.SnackbarHost
import net.thunderbird.components.ui.bolt.organism.snackbar.SnackbarHostState
import net.thunderbird.components.ui.bolt.organism.snackbar.rememberSnackbarHostState
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.android.common.activity.CreateDocumentResultContract
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.mail.addresslist.internal.AddressExportFormat
import net.thunderbird.feature.mail.addresslist.internal.AddressExportOptions
import net.thunderbird.feature.mail.addresslist.internal.AddressExportResult
import net.thunderbird.feature.mail.addresslist.internal.R
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Effect
import net.thunderbird.feature.mail.addresslist.internal.ui.AddressListContract.Event
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun AddressListScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddressListContract.ViewModel = koinViewModel<AddressListViewModel>(),
) {
    val context = LocalContext.current
    var isBrowserOpen by rememberSaveable { mutableStateOf(false) }
    val chooseExportFile = rememberExportFileChooser { uri, options ->
        viewModel.event(Event.OnExportFileChosen(uri.toString(), options))
    }
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            is Effect.ChooseExportFile -> chooseExportFile(effect)
            Effect.NavigateBack -> onBack()
        }
    }

    if (isBrowserOpen) {
        AddressBrowserScreen(
            onAddressClick = { context.writeMessageTo(it.address) },
            onBack = { isBrowserOpen = false },
            modifier = modifier,
        )
        return
    }

    BackHandler { dispatch(Event.OnBackClick) }

    val snackbarHostState = rememberSnackbarHostState()
    ExportResultMessage(state.value.exportResult, snackbarHostState, onShow = { dispatch(Event.OnExportResultShown) })

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.address_list_title),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        AddressListContent(
            state = state.value,
            onShowAddressesClick = { isBrowserOpen = true },
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }
}

/**
 * @return Lets the user choose where to save the file.
 */
@Composable
private fun rememberExportFileChooser(
    onChooseFile: (uri: Uri, options: AddressExportOptions) -> Unit,
): (Effect.ChooseExportFile) -> Unit {
    val context = LocalContext.current

    // The options have to be available after the app was closed while the user was choosing a file.
    var format by rememberSaveable { mutableStateOf(AddressExportFormat.CSV) }
    var includeAutomated by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(CreateDocumentResultContract()) { uri ->
        if (uri != null) onChooseFile(uri, AddressExportOptions(format, includeAutomated))
    }

    return { effect ->
        format = effect.options.format
        includeAutomated = effect.options.includeAutomated
        try {
            launcher.launch(CreateDocumentResultContract.Input(effect.suggestedName, format.mimeType))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.address_list_export_no_file_manager, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun ExportResultMessage(
    result: AddressExportResult?,
    snackbarHostState: SnackbarHostState,
    onShow: () -> Unit,
) {
    val resources = LocalResources.current
    LaunchedEffect(result) {
        if (result != null) {
            snackbarHostState.showSnackbar(resources.getText(result))
            onShow()
        }
    }
}

private fun Resources.getText(result: AddressExportResult): String = when (result) {
    is AddressExportResult.Success -> {
        getQuantityString(R.plurals.address_list_exported, result.addressCount, result.addressCount)
    }

    is AddressExportResult.EmailsExported -> {
        val exported = getQuantityString(R.plurals.address_list_emails_exported, result.emailCount, result.emailCount)
        val missing = getQuantityString(
            R.plurals.address_list_emails_missing,
            result.missingCount,
            result.missingCount,
        )
        if (result.missingCount == 0) exported else "$exported $missing"
    }

    AddressExportResult.Failure -> getString(R.string.address_list_export_failed)
}

/**
 * Opens the screen of this app, and doesn't ask for another one.
 */
private fun Context.writeMessageTo(address: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).setPackage(packageName)
    startActivity(intent)
}
