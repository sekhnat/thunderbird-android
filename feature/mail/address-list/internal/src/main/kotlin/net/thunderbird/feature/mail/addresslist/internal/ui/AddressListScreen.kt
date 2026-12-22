package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            Effect.NavigateBack -> onBack()
        }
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
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }
}
