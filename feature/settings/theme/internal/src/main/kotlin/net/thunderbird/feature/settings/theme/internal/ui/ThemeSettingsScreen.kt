package net.thunderbird.feature.settings.theme.internal.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.settings.theme.internal.R
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Effect
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Event
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun ThemeSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ThemeSettingsContract.ViewModel = koinViewModel<ThemeSettingsViewModel>(),
) {
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            Effect.NavigateBack -> onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(R.string.theme_settings_title),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        ThemeSettingsContent(
            state = state.value,
            onEvent = dispatch,
            contentPadding = contentPadding,
        )
    }

    if (state.value.launcherIconToConfirm != null) {
        AlertDialog(
            title = stringResource(R.string.theme_settings_launcher_icon_confirm_title),
            text = stringResource(R.string.theme_settings_launcher_icon_confirm_text),
            confirmText = stringResource(R.string.theme_settings_launcher_icon_confirm_action),
            onConfirmClick = { dispatch(Event.OnLauncherIconConfirmClick) },
            onDismissRequest = { dispatch(Event.OnLauncherIconDismissClick) },
            dismissText = stringResource(R.string.theme_settings_launcher_icon_cancel_action),
            onDismissClick = { dispatch(Event.OnLauncherIconDismissClick) },
        )
    }
}
