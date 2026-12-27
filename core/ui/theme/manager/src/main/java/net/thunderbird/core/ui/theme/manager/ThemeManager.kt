package net.thunderbird.core.ui.theme.manager

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.google.android.material.color.MaterialColors
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.plus
import net.thunderbird.core.preference.AppTheme
import net.thunderbird.core.preference.GeneralSettings
import net.thunderbird.core.preference.GeneralSettingsManager
import net.thunderbird.core.preference.SubTheme
import net.thunderbird.core.preference.display.coreSettings.ColorTheme
import net.thunderbird.core.preference.display.coreSettings.ThemeAppearance
import net.thunderbird.core.preference.update
import net.thunderbird.core.ui.theme.api.Theme
import net.thunderbird.core.ui.theme.api.ThemeColors
import net.thunderbird.core.ui.theme.api.ThemeColorsProvider
import net.thunderbird.core.ui.theme.api.ThemeManager
import net.thunderbird.core.ui.theme.api.ThemeProvider
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

private const val TAG = "ThemeManager"

@Suppress("TooManyFunctions")
class ThemeManager(
    private val context: Context,
    private val themeProvider: ThemeProvider,
    private val generalSettingsManager: GeneralSettingsManager,
    private val appCoroutineScope: CoroutineScope,
) : ThemeManager, ThemeColorsProvider {

    // Creating the colors of a dynamic theme is slow, so contexts that already have the right look are used again
    private val looks: MutableMap<Context, Look> = Collections.synchronizedMap(WeakHashMap())
    private val applicationContexts = ConcurrentHashMap<Theme, ThemedApplicationContext>()

    private val generalSettings: GeneralSettings
        get() = generalSettingsManager.getConfig()

    override val appTheme: Theme
        get() = when (generalSettings.display.coreSettings.appTheme) {
            AppTheme.LIGHT -> Theme.LIGHT
            AppTheme.DARK -> Theme.DARK
            AppTheme.FOLLOW_SYSTEM -> getSystemTheme()
        }

    override val messageViewTheme: Theme
        get() = resolveTheme(generalSettings.display.coreSettings.messageViewTheme)

    override val messageComposeTheme: Theme
        get() = resolveTheme(generalSettings.display.coreSettings.messageComposeTheme)

    val appearance: ThemeAppearance
        get() = generalSettings.display.coreSettings.appearance

    val appearanceFlow: Flow<ThemeAppearance>
        get() = generalSettingsManager.getConfigFlow()
            .map { it.display.coreSettings.appearance }
            .distinctUntilChanged()

    fun init() {
        generalSettingsManager.getSettingsFlow()
            .map { it.display.coreSettings.appTheme }
            .distinctUntilChanged()
            .onEach {
                updateAppTheme(it)
            }
            .launchIn(appCoroutineScope + Dispatchers.Main.immediate)
    }

    private fun updateAppTheme(appTheme: AppTheme) {
        val defaultNightMode = when (appTheme) {
            AppTheme.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppTheme.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            AppTheme.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(defaultNightMode)
    }

    /**
     * Sets the theme of [activity]. Needs to be called before the activity creates any views.
     */
    fun applyAppTheme(activity: Activity) {
        val look = Look(appearance, activity.getNightModeTheme())
        applyTheme(activity, themeProvider.appThemeResourceId)
        looks[activity] = look
    }

    fun applyTranslucentDialogTheme(activity: Activity) =
        applyTheme(activity, themeProvider.translucentDialogThemeResourceId)

    /**
     * Returns a context with the current look of the app in the light or dark version, regardless of [context]'s theme.
     *
     * This is [context] itself if it already has that look.
     */
    fun createThemedContext(context: Context, theme: Theme): Context {
        val look = Look(appearance, theme)
        return when {
            looks[context] == look -> context
            context === this.context -> getThemedApplicationContext(look)
            else -> createThemedContext(context, look)
        }
    }

    private fun createThemedContext(context: Context, look: Look): Context =
        createThemedContext(context, look.theme, getThemeResourceId(look.theme), look.appearance)
            .also { looks[it] = look }

    private fun getThemedApplicationContext(look: Look): Context {
        val configuration = Configuration(context.resources.configuration)
        val cached = applicationContexts[look.theme]
            ?.takeIf { it.look == look && it.configuration == configuration }

        return cached?.themedContext ?: createThemedContext(context, look).also { themedContext ->
            applicationContexts[look.theme] = ThemedApplicationContext(look, configuration, themedContext)
        }
    }

    fun createDialogContext(context: Context): Context =
        createThemedContext(context, appTheme, themeProvider.dialogThemeResourceId, appearance)

    override fun isAvailable(colorTheme: ColorTheme): Boolean =
        !colorTheme.isDynamic || DynamicColors.isDynamicColorAvailable()

    override fun getColors(theme: Theme): ThemeColors? {
        return if (appearance.availableColorTheme == ColorTheme.THUNDERBIRD) {
            null
        } else {
            createThemedContext(context, theme).getThemeColors()
        }
    }

    override fun getPreviewColors(appearance: ThemeAppearance, theme: Theme): ThemeColors =
        createThemedContext(context, theme, getThemeResourceId(theme), appearance).getThemeColors()

    private fun Context.getThemeColors(): ThemeColors {
        fun getColor(@AttrRes attribute: Int) = MaterialColors.getColor(this, attribute, TAG)

        return ThemeColors(
            primary = getColor(AppCompatR.attr.colorPrimary),
            onPrimary = getColor(MaterialR.attr.colorOnPrimary),
            surface = getColor(MaterialR.attr.colorSurface),
            onSurface = getColor(MaterialR.attr.colorOnSurface),
            onSurfaceVariant = getColor(MaterialR.attr.colorOnSurfaceVariant),
            surfaceContainerHigh = getColor(MaterialR.attr.colorSurfaceContainerHigh),
            outlineVariant = getColor(MaterialR.attr.colorOutlineVariant),
        )
    }

    private fun applyTheme(activity: Activity, @StyleRes themeResourceId: Int) {
        activity.setTheme(themeResourceId)

        val appearance = appearance
        if (appearance.availableColorTheme.isDynamic) {
            DynamicColors.applyToActivityIfAvailable(activity, createDynamicColorsOptions(appearance))
        }
        applyOverlays(activity.theme, activity.getNightModeTheme(), appearance)
    }

    private fun createThemedContext(
        context: Context,
        theme: Theme,
        @StyleRes themeResourceId: Int,
        appearance: ThemeAppearance,
    ): Context {
        val baseContext = ContextThemeWrapper(context, themeResourceId)

        val themedContext = if (appearance.availableColorTheme.isDynamic) {
            DynamicColors.wrapContextIfAvailable(baseContext, createDynamicColorsOptions(appearance)).apply {
                // With a custom color this context has its own resources, and Android only copies a part of the base
                // theme to it. This adds the missing attributes and keeps the colors that were set.
                this.theme.applyStyle(themeResourceId, false)
            }
        } else {
            baseContext
        }
        applyOverlays(themedContext.theme, theme, appearance)
        return themedContext
    }

    @StyleRes
    private fun getThemeResourceId(theme: Theme): Int = when (theme) {
        Theme.LIGHT -> themeProvider.appLightThemeResourceId
        Theme.DARK -> themeProvider.appDarkThemeResourceId
    }

    private fun applyOverlays(target: Resources.Theme, theme: Theme, appearance: ThemeAppearance) {
        val colorTheme = appearance.availableColorTheme
        val overlays = listOfNotNull(
            themeProvider.getColorOverlayResourceId(colorTheme, theme),
            themeProvider.accentOverlayResourceId.takeIf { colorTheme != ColorTheme.THUNDERBIRD },
            themeProvider.getCornerOverlayResourceId(appearance.cornerStyle),
            themeProvider.getFontOverlayResourceId(appearance.font),
        )
        overlays.forEach { target.applyStyle(it, true) }
    }

    /**
     * The settings can contain a theme that this device doesn't support, e.g. after importing them.
     */
    private val ThemeAppearance.availableColorTheme: ColorTheme
        get() = if (isAvailable(colorTheme)) colorTheme else ColorTheme.THUNDERBIRD

    private fun createDynamicColorsOptions(appearance: ThemeAppearance): DynamicColorsOptions {
        val builder = DynamicColorsOptions.Builder()
        if (appearance.colorTheme == ColorTheme.CUSTOM) {
            builder.setContentBasedSource(appearance.customColor)
        }
        return builder.build()
    }

    fun toggleMessageViewTheme() {
        if (messageViewTheme === Theme.DARK) {
            generalSettingsManager.update { settings ->
                settings.copy(
                    display = settings.display.copy(
                        coreSettings = settings.display.coreSettings.copy(
                            messageViewTheme = SubTheme.LIGHT,
                        ),
                    ),
                )
            }
        } else {
            generalSettingsManager.update { settings ->
                settings.copy(
                    display = settings.display.copy(
                        coreSettings = settings.display.coreSettings.copy(
                            messageViewTheme = SubTheme.DARK,
                        ),
                    ),
                )
            }
        }
    }

    private fun resolveTheme(theme: SubTheme): Theme = when (theme) {
        SubTheme.LIGHT -> Theme.LIGHT
        SubTheme.DARK -> Theme.DARK
        SubTheme.USE_GLOBAL -> appTheme
    }

    private fun getSystemTheme(): Theme = context.getNightModeTheme()

    private fun Context.getNightModeTheme(): Theme {
        return when (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
            Configuration.UI_MODE_NIGHT_YES -> Theme.DARK
            else -> Theme.LIGHT
        }
    }

    private val ColorTheme.isDynamic: Boolean
        get() = this == ColorTheme.WALLPAPER || this == ColorTheme.CUSTOM
}

private data class Look(
    val appearance: ThemeAppearance,
    val theme: Theme,
)

private class ThemedApplicationContext(
    val look: Look,
    val configuration: Configuration,
    val themedContext: Context,
)
