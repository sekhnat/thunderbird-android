package net.thunderbird.feature.settings.theme.internal.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.molecule.input.TextInput
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.settings.theme.internal.R
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Event

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomColorSelection(
    color: Int,
    colorCode: String,
    isColorCodeValid: Boolean,
    onEvent: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default)) {
        FlowRow(modifier = Modifier.selectableGroup()) {
            SuggestedColor.entries.forEach { suggestedColor ->
                ColorButton(
                    color = suggestedColor,
                    isSelected = suggestedColor.argb == color,
                    onClick = { onEvent(Event.OnColorClick(suggestedColor.argb)) },
                )
            }
        }
        TextInput(
            text = colorCode,
            onTextChange = { onEvent(Event.OnColorCodeChange(it)) },
            label = stringResource(R.string.theme_settings_color_code_label),
            errorMessage = if (isColorCodeValid) null else stringResource(R.string.theme_settings_color_code_error),
            contentPadding = PaddingValues(),
        )
        ButtonFilled(
            text = stringResource(R.string.theme_settings_color_code_action),
            onClick = { onEvent(Event.OnColorCodeApplyClick) },
            enabled = isColorCodeValid,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ColorButton(color: SuggestedColor, isSelected: Boolean, onClick: () -> Unit) {
    val name = stringResource(color.nameResId)
    Box(
        modifier = Modifier
            .size(BoltTheme.sizes.minTouchTarget)
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(BoltTheme.sizes.iconLarge)
                .background(Color(color.argb), CircleShape)
                .selectionBorder(isSelected, CircleShape),
        )
    }
}

private enum class SuggestedColor(val argb: Int, @param:StringRes val nameResId: Int) {
    BLUE(0xFF1373D9.toInt(), R.string.theme_settings_color_blue),
    INDIGO(0xFF4F46C8.toInt(), R.string.theme_settings_color_indigo),
    PURPLE(0xFF8E3FB5.toInt(), R.string.theme_settings_color_purple),
    PINK(0xFFC2185B.toInt(), R.string.theme_settings_color_pink),
    RED(0xFFC62828.toInt(), R.string.theme_settings_color_red),
    ORANGE(0xFFE06A00.toInt(), R.string.theme_settings_color_orange),
    YELLOW(0xFFC79A00.toInt(), R.string.theme_settings_color_yellow),
    GREEN(0xFF2E7D32.toInt(), R.string.theme_settings_color_green),
    TEAL(0xFF00897B.toInt(), R.string.theme_settings_color_teal),
    GRAY(0xFF607D8B.toInt(), R.string.theme_settings_color_gray),
}
