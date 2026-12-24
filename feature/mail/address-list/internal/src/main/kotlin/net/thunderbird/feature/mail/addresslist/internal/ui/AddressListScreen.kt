package net.thunderbird.feature.mail.addresslist.internal.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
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
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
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

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.address_list_title),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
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
 * Opens the screen of this app, and doesn't ask for another one.
 */
private fun Context.writeMessageTo(address: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).setPackage(packageName)
    startActivity(intent)
}
