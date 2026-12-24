@file:JvmName("ComposeTextStyle")

package com.fsck.k9.activity.compose

import net.thunderbird.core.preference.interaction.InteractionSettings
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont

/**
 * The font and size the user has chosen for new messages.
 */
fun InteractionSettings.toDefaultTextStyle(): DefaultTextStyle = DefaultTextStyle(
    font = TextFont.entries.firstOrNull { it.name == composeFont },
    size = composeFontSize.takeIf { it in DefaultTextStyle.SIZES.first()..DefaultTextStyle.SIZES.last() },
)
