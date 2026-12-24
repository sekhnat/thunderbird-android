package net.thunderbird.feature.mail.message.list.internal.color.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonIcon
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyLarge
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.mail.message.list.color.MessageColorRule
import net.thunderbird.feature.mail.message.list.color.RuleColor
import net.thunderbird.feature.mail.message.list.color.RuleImportance
import net.thunderbird.feature.mail.message.list.internal.R
import net.thunderbird.feature.mail.message.list.internal.color.ui.MessageColorRulesContract.Event

@Composable
internal fun MessageColorRulesContent(
    rules: ImmutableList<MessageColorRule>,
    onEvent: (Event) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(vertical = BoltTheme.spacings.double),
    ) {
        item {
            TextBodyMedium(
                text = stringResource(R.string.message_color_rules_description),
                modifier = Modifier.padding(horizontal = BoltTheme.spacings.double),
            )
        }
        itemsIndexed(items = rules, key = { _, rule -> rule.id }) { index, rule ->
            RuleItem(rule = rule, isFirst = index == 0, onEvent = onEvent)
        }
        item {
            ButtonFilled(
                text = stringResource(R.string.message_color_rules_add_action),
                onClick = { onEvent(Event.OnAddClick) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(BoltTheme.spacings.double),
            )
        }
    }
}

@Composable
private fun RuleItem(rule: MessageColorRule, isFirst: Boolean, onEvent: (Event) -> Unit) {
    val description = describe(rule)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEvent(Event.OnRuleClick(rule)) }
            .heightIn(min = BoltTheme.sizes.minTouchTarget)
            .padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.default),
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ColorDot(rule.color)
        TextBodyLarge(text = description, modifier = Modifier.weight(1f))
        if (!isFirst) {
            ButtonIcon(
                onClick = { onEvent(Event.OnMoveUpClick(rule)) },
                imageVector = Icons.Outlined.ExpandLess,
                contentDescription = stringResource(R.string.message_color_rules_move_up_action, description),
            )
        }
    }
}

@Composable
internal fun ColorDot(color: RuleColor, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(BoltTheme.sizes.icon)
            .clip(CircleShape)
            .background(Color(color.argb)),
    )
}

@Composable
private fun describe(rule: MessageColorRule): String {
    return listOfNotNull(
        rule.sender.takeIf { it.isNotBlank() }?.let { stringResource(R.string.message_color_rules_from, it) },
        rule.subjectWords.takeIf { it.isNotBlank() }?.let { stringResource(R.string.message_color_rules_subject, it) },
        if (rule.isUnreadOnly) stringResource(R.string.message_color_rules_unread) else null,
        when (rule.importance) {
            RuleImportance.HIGH -> stringResource(R.string.message_color_rules_importance_high)
            RuleImportance.LOW -> stringResource(R.string.message_color_rules_importance_low)
            null -> null
        },
    ).joinToString(separator = " · ")
}
