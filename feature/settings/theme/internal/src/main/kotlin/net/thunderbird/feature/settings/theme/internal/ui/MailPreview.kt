package net.thunderbird.feature.settings.theme.internal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import net.thunderbird.components.ui.bolt.atom.DividerHorizontal
import net.thunderbird.components.ui.bolt.atom.Surface
import net.thunderbird.components.ui.bolt.atom.card.CardOutlined
import net.thunderbird.components.ui.bolt.atom.icon.Icon
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.atom.text.TextTitleSmall
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.settings.theme.internal.R

/**
 * Shows what a message list looks like with the current theme.
 */
@Composable
internal fun MailPreview(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.theme_settings_preview_description)

    CardOutlined(modifier = modifier.clearAndSetSemantics { contentDescription = description }) {
        Surface(color = BoltTheme.colors.surfaceContainer) {
            TextTitleMedium(
                text = stringResource(R.string.theme_settings_preview_folder),
                modifier = Modifier.fillMaxWidth().padding(BoltTheme.spacings.double),
            )
        }
        Surface {
            Column {
                PreviewMessage(
                    subject = stringResource(R.string.theme_settings_preview_first_subject),
                    text = stringResource(R.string.theme_settings_preview_first_text),
                    color = BoltTheme.colors.primary,
                )
                DividerHorizontal()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PreviewMessage(
                        subject = stringResource(R.string.theme_settings_preview_second_subject),
                        text = stringResource(R.string.theme_settings_preview_second_text),
                        color = BoltTheme.colors.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        modifier = Modifier.padding(BoltTheme.spacings.double),
                        shape = BoltTheme.shapes.large,
                        color = BoltTheme.colors.primaryContainer,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Send,
                            modifier = Modifier.padding(BoltTheme.spacings.default),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMessage(subject: String, text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(BoltTheme.spacings.double),
        horizontalArrangement = Arrangement.spacedBy(BoltTheme.spacings.default),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(BoltTheme.sizes.iconLarge).background(color, CircleShape))
        Column {
            TextTitleSmall(text = subject)
            TextBodyMedium(text = text, color = BoltTheme.colors.onSurfaceVariant)
        }
    }
}
