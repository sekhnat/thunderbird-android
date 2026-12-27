package net.thunderbird.feature.settings.theme.internal.ui

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.thunderbird.core.common.appConfig.PlatformConfigProvider
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.core.preference.display.coreSettings.AppFont
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.CornerStyle
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeColors
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider
import net.thunderbird.feature.settings.theme.LauncherIcon
import net.thunderbird.feature.settings.theme.LauncherIconManager
import net.thunderbird.feature.settings.theme.LauncherIconOption
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Effect
import net.thunderbird.feature.settings.theme.internal.ui.ThemeSettingsContract.Event

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeSettingsViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val generalSettingsManager = FakeGeneralSettingsManager()
    private val launcherIconManager = FakeLauncherIconManager()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `should only offer color themes that the device supports`() = runTest(testDispatcher) {
        val testSubject = createTestSubject(unavailable = setOf(ColorTheme.WALLPAPER, ColorTheme.CUSTOM))

        assertThat(testSubject.state.value.colorThemes).extracting { it.colorTheme }.containsExactly(
            ColorTheme.THUNDERBIRD,
            ColorTheme.BLACK,
            ColorTheme.FOREST,
            ColorTheme.PLUM,
            ColorTheme.SEPIA,
            ColorTheme.HIGH_CONTRAST,
        )
    }

    @Test
    fun `should save the chosen look`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnColorThemeClick(ColorTheme.SEPIA))
        testSubject.event(Event.OnCornerStyleClick(CornerStyle.ROUND))
        testSubject.event(Event.OnFontClick(AppFont.SERIF))

        val expected = ThemeAppearance(
            colorTheme = ColorTheme.SEPIA,
            cornerStyle = CornerStyle.ROUND,
            font = AppFont.SERIF,
        )
        assertThat(generalSettingsManager.appearance).isEqualTo(expected)
        assertThat(testSubject.state.value.appearance).isEqualTo(expected)
    }

    @Test
    fun `should use a suggested color`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnColorClick(GREEN))

        assertThat(generalSettingsManager.appearance)
            .isEqualTo(ThemeAppearance(colorTheme = ColorTheme.CUSTOM, customColor = GREEN))
        assertThat(testSubject.state.value.colorCode).isEqualTo("#2E7D32")
    }

    @Test
    fun `should use an entered color only after it was applied`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnColorCodeChange("2e7d32"))
        assertThat(generalSettingsManager.appearance).isEqualTo(ThemeAppearance())
        testSubject.event(Event.OnColorCodeApplyClick)

        assertThat(generalSettingsManager.appearance)
            .isEqualTo(ThemeAppearance(colorTheme = ColorTheme.CUSTOM, customColor = GREEN))
    }

    @Test
    fun `should ignore an invalid color`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnColorCodeChange("#12"))
        testSubject.event(Event.OnColorCodeApplyClick)

        assertThat(testSubject.state.value.isColorCodeValid).isFalse()
        assertThat(generalSettingsManager.appearance).isEqualTo(ThemeAppearance())
    }

    @Test
    fun `should change the launcher icon only after confirming`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnLauncherIconClick(LauncherIcon.PLUM))
        assertThat(testSubject.state.value.launcherIconToConfirm).isEqualTo(LauncherIcon.PLUM)
        assertThat(launcherIconManager.getIcon()).isEqualTo(LauncherIcon.DEFAULT)
        testSubject.event(Event.OnLauncherIconConfirmClick)

        assertThat(launcherIconManager.getIcon()).isEqualTo(LauncherIcon.PLUM)
        assertThat(testSubject.state.value.launcherIcon).isEqualTo(LauncherIcon.PLUM)
        assertThat(testSubject.state.value.launcherIconToConfirm).isNull()
    }

    @Test
    fun `should keep the launcher icon when dismissing the question`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.event(Event.OnLauncherIconClick(LauncherIcon.PLUM))
        testSubject.event(Event.OnLauncherIconDismissClick)

        assertThat(launcherIconManager.getIcon()).isEqualTo(LauncherIcon.DEFAULT)
        assertThat(testSubject.state.value.launcherIconToConfirm).isNull()
    }

    @Test
    fun `should reset the look but not the launcher icon`() = runTest(testDispatcher) {
        launcherIconManager.setIcon(LauncherIcon.FOREST)
        val testSubject = createTestSubject()
        testSubject.event(Event.OnColorClick(GREEN))
        testSubject.event(Event.OnCornerStyleClick(CornerStyle.SQUARE))

        testSubject.event(Event.OnResetClick)

        assertThat(generalSettingsManager.appearance).isEqualTo(ThemeAppearance())
        assertThat(testSubject.state.value.colorCode).isEqualTo("#1373D9")
        assertThat(launcherIconManager.getIcon()).isEqualTo(LauncherIcon.FOREST)
    }

    @Test
    fun `should navigate back`() = runTest(testDispatcher) {
        val testSubject = createTestSubject()

        testSubject.effect.test {
            testSubject.event(Event.OnBackClick)

            assertThat(awaitItem()).isEqualTo(Effect.NavigateBack)
        }
    }

    private fun createTestSubject(unavailable: Set<ColorTheme> = emptySet()) = ThemeSettingsViewModel(
        generalSettingsManager = generalSettingsManager,
        themeColorsProvider = FakeThemeColorsProvider(unavailable),
        launcherIconManager = launcherIconManager,
        backgroundDispatcher = testDispatcher,
    )

    private companion object {
        const val GREEN = 0xFF2E7D32.toInt()
    }
}

private class FakeThemeColorsProvider(private val unavailable: Set<ColorTheme>) : ThemeColorsProvider {
    override fun isAvailable(colorTheme: ColorTheme): Boolean = colorTheme !in unavailable
    override fun getColors(theme: Theme): ThemeColors? = null
    override fun getPreviewColors(appearance: ThemeAppearance, theme: Theme) = ThemeColors(0, 0, 0, 0, 0, 0, 0)
}

private class FakeLauncherIconManager : LauncherIconManager {
    private var icon = LauncherIcon.DEFAULT

    override val options: List<LauncherIconOption> = emptyList()
    override fun getIcon(): LauncherIcon = icon
    override fun setIcon(icon: LauncherIcon) {
        this.icon = icon
    }
}

private class FakeGeneralSettingsManager : GeneralSettingsManager {
    private val generalSettings = MutableStateFlow(
        GeneralSettings(
            platformConfigProvider = object : PlatformConfigProvider {
                override val isDebug: Boolean = false
            },
        ),
    )

    val appearance: ThemeAppearance
        get() = generalSettings.value.display.coreSettings.appearance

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
