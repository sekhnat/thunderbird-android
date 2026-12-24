package com.fsck.k9.activity.compose

import assertk.assertThat
import assertk.assertions.isEqualTo
import net.thunderbird.core.preference.interaction.InteractionSettings
import net.thunderbird.feature.mail.message.composer.richtext.DefaultTextStyle
import net.thunderbird.feature.mail.message.composer.richtext.TextFont
import org.junit.Test

class ComposeTextStyleTest {
    @Test
    fun `no font and size should be set by default`() {
        assertThat(InteractionSettings().toDefaultTextStyle()).isEqualTo(DefaultTextStyle.NONE)
    }

    @Test
    fun `chosen font and size should be used`() {
        // Arrange
        val settings = InteractionSettings(composeFont = "CALIBRI", composeFontSize = 11)

        // Act
        val result = settings.toDefaultTextStyle()

        // Assert
        assertThat(result).isEqualTo(DefaultTextStyle(TextFont.CALIBRI, size = 11))
    }

    @Test
    fun `invalid values of imported settings should be ignored`() {
        // Arrange
        val settings = InteractionSettings(composeFont = "Comic Sans", composeFontSize = 3)

        // Act
        val result = settings.toDefaultTextStyle()

        // Assert
        assertThat(result).isEqualTo(DefaultTextStyle.NONE)
    }
}
