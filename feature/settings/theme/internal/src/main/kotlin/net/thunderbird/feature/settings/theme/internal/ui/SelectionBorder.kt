package net.thunderbird.feature.settings.theme.internal.ui

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import net.thunderbird.components.ui.bolt.theme.BoltTheme

private val SELECTED_BORDER_WIDTH = 3.dp
private val BORDER_WIDTH = 1.dp

@Composable
internal fun Modifier.selectionBorder(isSelected: Boolean, shape: Shape): Modifier = if (isSelected) {
    border(SELECTED_BORDER_WIDTH, BoltTheme.colors.primary, shape)
} else {
    border(BORDER_WIDTH, BoltTheme.colors.outlineVariant, shape)
}
