package net.thunderbird.feature.mail.message.list.internal.color.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleSmall
import net.thunderbird.components.ui.bolt.molecule.input.SelectInput
import net.thunderbird.components.ui.bolt.molecule.input.SwitchInput
import net.thunderbird.components.ui.bolt.molecule.input.TextInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.list.color.RuleColor
import net.thunderbird.feature.mail.message.list.color.RuleImportance
import net.thunderbird.feature.mail.message.list.internal.R
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Editor
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Event

private val SELECTION_BORDER_WIDTH = 2.dp

@Composable
internal fun MessageColorRuleEditor(
    editor: Editor,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val rule = editor.rule
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(vertical = BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
    ) {
        TextBodyMedium(
            text = stringResource(R.string.message_color_rules_editor_description),
            modifier = Modifier.padding(horizontal = BoltTheme.spacings.double),
        )
        TextInput(
            text = rule.sender,
            onTextChange = { onEvent(Event.OnRuleChange(rule.copy(sender = it))) },
            label = stringResource(R.string.message_color_rules_sender_label),
        )
        TextInput(
            text = rule.subjectWords,
            onTextChange = { onEvent(Event.OnRuleChange(rule.copy(subjectWords = it))) },
            label = stringResource(R.string.message_color_rules_subject_label),
        )
        ImportanceInput(
            importance = rule.importance,
            onImportanceChange = { onEvent(Event.OnRuleChange(rule.copy(importance = it))) },
        )
        SwitchInput(
            text = stringResource(R.string.message_color_rules_unread_label),
            checked = rule.isUnreadOnly,
            onCheckedChange = { onEvent(Event.OnRuleChange(rule.copy(isUnreadOnly = it))) },
        )
        ColorInput(
            color = rule.color,
            onColorChange = { onEvent(Event.OnRuleChange(rule.copy(color = it))) },
        )
        Buttons(isSaveEnabled = rule.hasCondition, isNew = editor.isNew, onEvent = onEvent)
    }
}

@Composable
private fun Buttons(isSaveEnabled: Boolean, isNew: Boolean, onEvent: (Event) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = BoltTheme.spacings.double)) {
        ButtonFilled(
            text = stringResource(R.string.message_color_rules_save_action),
            onClick = { onEvent(Event.OnSaveClick) },
            enabled = isSaveEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!isNew) {
            ButtonOutlined(
                text = stringResource(R.string.message_color_rules_delete_action),
                onClick = { onEvent(Event.OnDeleteClick) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ImportanceInput(importance: RuleImportance?, onImportanceChange: (RuleImportance?) -> Unit) {
    val resources = LocalResources.current
    SelectInput(
        options = (listOf(null) + RuleImportance.entries).toImmutableList(),
        selectedOption = importance,
        onOptionChange = onImportanceChange,
        optionToStringTransformation = { option ->
            resources.getString(
                when (option) {
                    RuleImportance.HIGH -> R.string.message_color_rules_importance_high
                    RuleImportance.LOW -> R.string.message_color_rules_importance_low
                    null -> R.string.message_color_rules_importance_any
                },
            )
        },
        label = stringResource(R.string.message_color_rules_importance_label),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorInput(color: RuleColor, onColorChange: (RuleColor) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = BoltTheme.spacings.double)) {
        TextTitleSmall(text = stringResource(R.string.message_color_rules_color_label))
        FlowRow(modifier = Modifier.selectableGroup()) {
            RuleColor.entries.forEach { option ->
                ColorButton(
                    color = option,
                    isSelected = option == color,
                    onClick = { onColorChange(option) },
                )
            }
        }
    }
}

@Composable
private fun ColorButton(color: RuleColor, isSelected: Boolean, onClick: () -> Unit) {
    val name = stringResource(color.nameResId)
    val border = if (isSelected) {
        Modifier.border(SELECTION_BORDER_WIDTH, BoltTheme.colors.onSurface, CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .size(BoltTheme.sizes.minTouchTarget)
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .then(border)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        ColorDot(color)
    }
}

@get:StringRes
private val RuleColor.nameResId: Int
    get() = when (this) {
        RuleColor.RED -> R.string.message_color_rules_color_red
        RuleColor.ORANGE -> R.string.message_color_rules_color_orange
        RuleColor.YELLOW -> R.string.message_color_rules_color_yellow
        RuleColor.GREEN -> R.string.message_color_rules_color_green
        RuleColor.TEAL -> R.string.message_color_rules_color_teal
        RuleColor.BLUE -> R.string.message_color_rules_color_blue
        RuleColor.PURPLE -> R.string.message_color_rules_color_purple
        RuleColor.PINK -> R.string.message_color_rules_color_pink
    }
