package net.thunderbird.android.provider

import android.app.Application
import android.content.Context
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNotSameInstanceAs
import assertk.assertions.isNull
import assertk.assertions.isSameInstanceAs
import com.google.android.material.color.MaterialColors
import kotlin.test.Test
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import net.thunderbird.components.ui.bolt.theme.thunderbird.thunderbirdThemeConfig
import net.thunderbird.core.common.appConfig.PlatformConfigProvider
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.preference.update
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.manager.ThemeManager
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.appcompat.R as AppCompatR
import app.k9mail.core.ui.legacy.designsystem.R as DesignSystemR
import com.google.android.material.R as MaterialR

private const val MIN_TEXT_CONTRAST = 4.5
private const val MIN_ICON_CONTRAST = 3.0
private const val ANDROID_11 = 30

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ThemeTest {
    private val context = RuntimeEnvironment.getApplication()
    private val generalSettingsManager = FakeGeneralSettingsManager()
    private val themeManager = ThemeManager(
        context = context,
        themeProvider = TbThemeProvider(),
        generalSettingsManager = generalSettingsManager,
        appCoroutineScope = MainScope(),
    )
    private val themeConfigFactory = ThemeConfigFactory(themeManager)

    @Test
    fun `text should be readable in all color themes`() {
        val problems = forEachColorTheme { themedContext, name ->
            textColorPairs.mapNotNull { (background, text) ->
                val contrast = themedContext.getContrast(background, text)
                "$name: ${text.name}: $contrast".takeIf { contrast < MIN_TEXT_CONTRAST }
            }
        }

        assertThat(problems).isEmpty()
    }

    @Test
    fun `stars should stand out in the high contrast theme`() {
        Theme.entries.forEach { theme ->
            setAppearance(ThemeAppearance(colorTheme = ColorTheme.HIGH_CONTRAST))
            val themedContext = themeManager.createThemedContext(context, theme)

            val contrast = themedContext.getContrast(MaterialR.attr.colorSurface, DesignSystemR.attr.iconStarColor)

            assertThat(contrast >= MIN_ICON_CONTRAST).isEqualTo(true)
        }
    }

    @Test
    fun `default colors should be the same in layouts and Compose`() {
        setAppearance(ThemeAppearance())
        val colors = thunderbirdThemeConfig.colors

        listOf(Theme.LIGHT to colors.light, Theme.DARK to colors.dark).forEach { (theme, expected) ->
            val themedContext = themeManager.createThemedContext(context, theme)

            assertThat(themedContext.getColorOf(AppCompatR.attr.colorPrimary)).isEqualTo(expected.primary.toArgb())
            assertThat(themedContext.getColorOf(MaterialR.attr.colorSurface)).isEqualTo(expected.surface.toArgb())
            assertThat(themedContext.getColorOf(AppCompatR.attr.colorError)).isEqualTo(expected.error.toArgb())
            assertThat(themedContext.getColorOf(MaterialR.attr.colorErrorContainer))
                .isEqualTo(expected.errorContainer.toArgb())
        }
    }

    @Test
    fun `Compose should use the default config for the default appearance`() {
        val result = themeConfigFactory.create(context, ThemeAppearance(), Theme.LIGHT)

        assertThat(result).isEqualTo(thunderbirdThemeConfig)
    }

    @Test
    fun `Compose should use the colors, corners and font of the chosen look`() {
        val appearance = ThemeAppearance(ColorTheme.FOREST, cornerStyle = CornerStyle.SQUARE, font = AppFont.SERIF)
        setAppearance(appearance)

        val result = themeConfigFactory.create(context, appearance, Theme.DARK)

        assertThat(result.colors.dark.surface.toArgb()).isEqualTo(themeManager.getColors(Theme.DARK)?.surface)
        assertThat(result.colors.dark.success).isEqualTo(thunderbirdThemeConfig.colors.dark.success)
        assertThat(result.shapes.full.topStart).isEqualTo(CornerSize(0.dp))
        assertThat(result.typography.bodyLarge.fontFamily).isEqualTo(FontFamily.Serif)
    }

    @Test
    fun `themes should not provide colors for the default theme`() {
        setAppearance(ThemeAppearance(font = AppFont.SERIF))

        assertThat(themeManager.getColors(Theme.LIGHT)).isNull()
    }

    @Test
    fun `own color should change the palette`() {
        setAppearance(ThemeAppearance(ColorTheme.CUSTOM, customColor = 0xFFC2185B.toInt()))
        val pink = themeManager.getColors(Theme.LIGHT)
        setAppearance(ThemeAppearance(ColorTheme.CUSTOM, customColor = 0xFF2E7D32.toInt()))
        val green = themeManager.getColors(Theme.LIGHT)

        assertThat(pink).isNotNull()
        assertThat(green).isNotNull()
        assertThat(pink?.primary).isNotEqualTo(green?.primary)
    }

    @Test
    fun `should use a context again as long as it has the right look`() {
        setAppearance(ThemeAppearance(ColorTheme.CUSTOM))
        val screenContext = ContextThemeWrapper(context, 0)
        val lightContext = themeManager.createThemedContext(screenContext, Theme.LIGHT)

        assertThat(themeManager.createThemedContext(lightContext, Theme.LIGHT)).isSameInstanceAs(lightContext)
        assertThat(themeManager.createThemedContext(lightContext, Theme.DARK)).isNotSameInstanceAs(lightContext)

        setAppearance(ThemeAppearance(ColorTheme.CUSTOM, customColor = 0xFFC2185B.toInt()))

        assertThat(themeManager.createThemedContext(lightContext, Theme.LIGHT)).isNotSameInstanceAs(lightContext)
    }

    @Test
    fun `should only create the colors for the application again when something changed`() {
        setAppearance(ThemeAppearance(ColorTheme.CUSTOM))
        val first = themeManager.createThemedContext(context, Theme.LIGHT)
        val second = themeManager.createThemedContext(context, Theme.LIGHT)
        RuntimeEnvironment.setQualifiers("+land")
        val afterConfigurationChange = themeManager.createThemedContext(context, Theme.LIGHT)

        assertThat(second).isSameInstanceAs(first)
        assertThat(afterConfigurationChange).isNotSameInstanceAs(first)
    }

    @Test
    @Config(sdk = [ANDROID_11])
    fun `should use the default colors when the device does not support the chosen theme`() {
        listOf(ColorTheme.WALLPAPER, ColorTheme.CUSTOM).forEach { colorTheme ->
            setAppearance(ThemeAppearance(colorTheme))

            assertThat(themeManager.isAvailable(colorTheme)).isEqualTo(false)
            assertThat(themeManager.getColors(Theme.LIGHT)).isNull()
        }
    }

    private fun forEachColorTheme(block: (Context, String) -> List<String>): List<String> {
        return ColorTheme.entries.flatMap { colorTheme ->
            setAppearance(ThemeAppearance(colorTheme))
            Theme.entries.flatMap { theme ->
                block(themeManager.createThemedContext(context, theme), "$colorTheme $theme")
            }
        }
    }

    private fun setAppearance(appearance: ThemeAppearance) = generalSettingsManager.update { settings ->
        settings.copy(
            display = settings.display.copy(
                coreSettings = settings.display.coreSettings.copy(appearance = appearance),
            ),
        )
    }

    private fun Context.getContrast(@AttrRes background: Int, @AttrRes foreground: Int): Double =
        ColorUtils.calculateContrast(getColorOf(foreground), getColorOf(background))

    private fun Context.getColorOf(@AttrRes attribute: Int): Int = MaterialColors.getColor(this, attribute, "ThemeTest")

    private val Int.name: String
        get() = context.resources.getResourceEntryName(this)

    private val textColorPairs = listOf(
        MaterialR.attr.colorSurface to MaterialR.attr.colorOnSurface,
        MaterialR.attr.colorSurface to MaterialR.attr.colorOnSurfaceVariant,
        MaterialR.attr.colorSurface to AppCompatR.attr.colorPrimary,
        MaterialR.attr.colorSurface to AppCompatR.attr.colorError,
        MaterialR.attr.colorSurfaceContainer to MaterialR.attr.colorOnSurface,
        MaterialR.attr.colorSurfaceContainer to MaterialR.attr.colorOnSurfaceVariant,
        MaterialR.attr.colorSurfaceContainerHighest to MaterialR.attr.colorOnSurface,
        MaterialR.attr.colorSurfaceContainerHighest to MaterialR.attr.colorOnSurfaceVariant,
        AppCompatR.attr.colorPrimary to MaterialR.attr.colorOnPrimary,
        MaterialR.attr.colorPrimaryContainer to MaterialR.attr.colorOnPrimaryContainer,
        MaterialR.attr.colorSecondary to MaterialR.attr.colorOnSecondary,
        MaterialR.attr.colorSecondaryContainer to MaterialR.attr.colorOnSecondaryContainer,
        MaterialR.attr.colorTertiary to MaterialR.attr.colorOnTertiary,
        MaterialR.attr.colorTertiaryContainer to MaterialR.attr.colorOnTertiaryContainer,
        AppCompatR.attr.colorError to MaterialR.attr.colorOnError,
        MaterialR.attr.colorErrorContainer to MaterialR.attr.colorOnErrorContainer,
        MaterialR.attr.colorSurfaceInverse to MaterialR.attr.colorOnSurfaceInverse,
    )
}

private class FakeGeneralSettingsManager : GeneralSettingsManager {
    private val generalSettings = MutableStateFlow(
        GeneralSettings(
            platformConfigProvider = object : PlatformConfigProvider {
                override val isDebug: Boolean = false
            },
        ),
    )

    @Deprecated("Use PreferenceManager<GeneralSettings>.getConfig() instead")
    override fun getSettings(): GeneralSettings = generalSettings.value

    @Deprecated("Use PreferenceManager<GeneralSettings>.getConfigFlow() instead")
    override fun getSettingsFlow(): Flow<GeneralSettings> = generalSettings

    override fun save(config: GeneralSettings) {
        generalSettings.value = config
    }

    override fun getConfig(): GeneralSettings = generalSettings.value

    override fun getConfigFlow(): Flow<GeneralSettings> = generalSettings
}
