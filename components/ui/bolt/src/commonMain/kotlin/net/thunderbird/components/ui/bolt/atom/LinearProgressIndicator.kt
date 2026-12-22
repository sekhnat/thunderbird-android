package net.thunderbird.components.ui.bolt.atom

import androidx.compose.material3.LinearProgressIndicator as Material3LinearProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import net.thunderbird.components.ui.bolt.PreviewWithThemes
import net.thunderbird.components.ui.bolt.theme.BoltTheme

@Composable
fun LinearProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = ProgressIndicatorDefaults.linearColor,
    trackColor: Color = BoltTheme.colors.surfaceContainerHighest,
) {
    Material3LinearProgressIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        trackColor = trackColor,
    )
}

@Composable
@Preview(showBackground = true)
internal fun LinearProgressIndicatorPreview() {
    PreviewWithThemes {
        LinearProgressIndicator(
            progress = { 0.75f },
        )
    }
}
