package net.thunderbird.feature.mail.message.list.internal.color.ui

import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import net.thunderbird.core.ui.contract.mvi.BaseViewModel
import net.thunderbird.feature.mail.message.list.color.MessageColorRule
import net.thunderbird.feature.mail.message.list.color.MessageColorRuleRepository
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Editor
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Effect
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Event
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.State

internal class MessageColorRulesViewModel(
    private val repository: MessageColorRuleRepository,
) : BaseViewModel<State, Event, Effect>(initialState = State()), MessageColorRulesContract.ViewModel {
    init {
        viewModelScope.launch {
            repository.rules.collect { rules -> updateState { it.copy(rules = rules.toImmutableList()) } }
        }
    }

    override fun event(event: Event) {
        when (event) {
            Event.OnAddClick -> edit(Editor(MessageColorRule(id = UUID.randomUUID().toString()), isNew = true))
            is Event.OnRuleClick -> edit(Editor(event.rule, isNew = false))
            is Event.OnMoveUpClick -> viewModelScope.launch { repository.moveUp(event.rule.id) }
            is Event.OnRuleChange -> updateState { it.copy(editor = it.editor?.copy(rule = event.rule)) }
            Event.OnSaveClick -> finishEditing { rule -> if (rule.hasCondition) repository.save(rule) }
            Event.OnDeleteClick -> finishEditing { rule -> repository.delete(rule.id) }
            Event.OnBackClick -> if (state.value.editor == null) emitEffect(Effect.NavigateBack) else edit(null)
        }
    }

    private fun edit(editor: Editor?) {
        updateState { it.copy(editor = editor) }
    }

    private fun finishEditing(action: suspend (MessageColorRule) -> Unit) {
        val rule = state.value.editor?.rule ?: return
        edit(null)
        viewModelScope.launch { action(rule) }
    }
}
