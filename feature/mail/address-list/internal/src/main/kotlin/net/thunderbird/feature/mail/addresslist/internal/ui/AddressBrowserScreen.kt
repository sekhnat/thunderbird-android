package net.thunderbird.feature.mail.addresslist.internal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observeWithoutEffect
import net.thunderbird.feature.mail.addresslist.KnownAddress
import net.thunderbird.feature.mail.addresslist.internal.R
import org.koin.compose.viewmodel.koinViewModel

/**
 * Displays the collected addresses to write to one of them, or to remove them.
 */
@Composable
internal fun AddressBrowserScreen(
    onAddressClick: (KnownAddress) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddressBrowserContract.ViewModel = koinViewModel<AddressBrowserViewModel>(),
) {
    val (state, dispatch) = viewModel.observeWithoutEffect()

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.address_list_browser_title),
                onBackClick = onBack,
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        AddressBrowserContent(
            state = state.value,
            isSelectable = false,
            onAddressClick = onAddressClick,
            onEvent = dispatch,
            modifier = Modifier
                .padding(contentPadding)
                .imePadding(),
        )
    }
}
