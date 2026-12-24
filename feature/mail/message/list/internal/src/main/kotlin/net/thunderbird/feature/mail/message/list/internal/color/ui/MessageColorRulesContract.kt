package net.thunderbird.feature.mail.message.list.internal.color.ui

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import net.thunderbird.core.ui.contract.mvi.UnidirectionalViewModel
import net.thunderbird.feature.mail.message.list.color.MessageColorRule

internal interface MessageColorRulesContract {
    interface ViewModel : UnidirectionalViewModel<State, Event, Effect>

    /**
     * @property editor The rule that is being edited, or `null` to show the list of rules.
     */
    data class State(
        val rules: ImmutableList<MessageColorRule> = persistentListOf(),
        val editor: Editor? = null,
    )

    data class Editor(val rule: MessageColorRule, val isNew: Boolean)

    sealed interface Event {
        data object OnAddClick : Event
        data class OnRuleClick(val rule: MessageColorRule) : Event
        data class OnMoveUpClick(val rule: MessageColorRule) : Event
        data class OnRuleChange(val rule: MessageColorRule) : Event
        data object OnSaveClick : Event
        data object OnDeleteClick : Event
        data object OnBackClick : Event
    }

    sealed interface Effect {
        data object NavigateBack : Effect
    }
}
