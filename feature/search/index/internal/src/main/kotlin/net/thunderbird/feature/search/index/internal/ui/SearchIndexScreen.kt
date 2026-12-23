package net.thunderbird.feature.search.index.internal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.search.index.internal.R
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.Effect
import net.thunderbird.feature.search.index.internal.ui.SearchIndexContract.Event
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun SearchIndexScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchIndexContract.ViewModel = koinViewModel<SearchIndexViewModel>(),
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
                title = stringResource(R.string.search_index_title),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        SearchIndexContent(
            state = state.value,
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }
}
