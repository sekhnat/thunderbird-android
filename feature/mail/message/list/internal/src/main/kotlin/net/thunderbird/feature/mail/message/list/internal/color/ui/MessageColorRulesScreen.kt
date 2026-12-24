package net.thunderbird.feature.mail.message.list.internal.color.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import net.thunderbird.components.ui.bolt.organism.TopAppBarWithBackButton
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.core.ui.contract.mvi.observe
import net.thunderbird.feature.mail.message.list.internal.R
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Effect
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Event
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun MessageColorRulesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MessageColorRulesContract.ViewModel = koinViewModel<MessageColorRulesViewModel>(),
) {
    val (state, dispatch) = viewModel.observe { effect ->
        when (effect) {
            Effect.NavigateBack -> onBack()
        }
    }
    val editor = state.value.editor

    BackHandler { dispatch(Event.OnBackClick) }

    Scaffold(
        topBar = {
            TopAppBarWithBackButton(
                title = stringResource(
                    when (editor?.isNew) {
                        null -> R.string.message_color_rules_title
                        true -> R.string.message_color_rules_add_title
                        false -> R.string.message_color_rules_edit_title
                    },
                ),
                onBackClick = { dispatch(Event.OnBackClick) },
            )
        },
        modifier = modifier,
    ) { contentPadding ->
        if (editor == null) {
            MessageColorRulesContent(
                rules = state.value.rules,
                onEvent = dispatch,
                contentPadding = contentPadding,
            )
        } else {
            MessageColorRuleEditor(
                editor = editor,
                onEvent = dispatch,
                contentPadding = contentPadding,
            )
        }
    }
}
