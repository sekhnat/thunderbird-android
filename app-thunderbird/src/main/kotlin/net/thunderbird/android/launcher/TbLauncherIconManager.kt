package net.thunderbird.android.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import net.thunderbird.android.R
import net.thunderbird.app.common.MainActivity
import net.thunderbird.feature.settings.theme.LauncherIcon
import net.thunderbird.feature.settings.theme.LauncherIconManager
import net.thunderbird.feature.settings.theme.LauncherIconOption
import app.k9mail.core.ui.legacy.theme2.thunderbird.R as ThemeR

/**
 * Switches between [MainActivity] and the activity aliases in the manifest. Each of them has a different icon.
 */
internal class TbLauncherIconManager(
    private val context: Context,
) : LauncherIconManager {
    private val packageManager = context.packageManager

    /**
     * The icons are adaptive icons, which older versions of Android don't support.
     */
    override val options: List<LauncherIconOption> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        LauncherIcon.entries.map { icon ->
            LauncherIconOption(
                icon = icon,
                logoResourceId = ThemeR.drawable.ic_app_logo,
                backgroundColorResourceId = icon.backgroundColorResourceId,
            )
        }
    } else {
        emptyList()
    }

    override fun getIcon(): LauncherIcon = findEnabledIcon() ?: LauncherIcon.DEFAULT

    override fun setIcon(icon: LauncherIcon) {
        // Enable the new icon first, so there is always at least one
        setEnabled(icon, isEnabled = true)
        LauncherIcon.entries
            .filter { it != icon }
            .forEach { setEnabled(it, isEnabled = false) }
    }

    /**
     * Goes back to the default icon if none of the icons is enabled.
     */
    fun restoreMissingIcon() {
        val isDefaultIconDisabled = packageManager.getComponentEnabledSetting(LauncherIcon.DEFAULT.componentName) ==
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED

        if (isDefaultIconDisabled && findEnabledIcon() == null) {
            setIcon(LauncherIcon.DEFAULT)
        }
    }

    private fun findEnabledIcon(): LauncherIcon? = LauncherIcon.entries.find { icon ->
        packageManager.getComponentEnabledSetting(icon.componentName) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    private fun setEnabled(icon: LauncherIcon, isEnabled: Boolean) {
        val state = if (isEnabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        packageManager.setComponentEnabledSetting(icon.componentName, state, PackageManager.DONT_KILL_APP)
    }

    private val LauncherIcon.componentName: ComponentName
        get() = ComponentName(
            context,
            when (this) {
                LauncherIcon.DEFAULT -> MainActivity::class.java.name
                LauncherIcon.BLACK -> "net.thunderbird.android.launcher.BlackIcon"
                LauncherIcon.FOREST -> "net.thunderbird.android.launcher.ForestIcon"
                LauncherIcon.PLUM -> "net.thunderbird.android.launcher.PlumIcon"
                LauncherIcon.SEPIA -> "net.thunderbird.android.launcher.SepiaIcon"
                LauncherIcon.HIGH_CONTRAST -> "net.thunderbird.android.launcher.HighContrastIcon"
            },
        )

    private val LauncherIcon.backgroundColorResourceId: Int
        get() = when (this) {
            LauncherIcon.DEFAULT -> ThemeR.color.launcher_icon_background
            LauncherIcon.BLACK -> R.color.launcher_icon_background_black
            LauncherIcon.FOREST -> R.color.launcher_icon_background_forest
            LauncherIcon.PLUM -> R.color.launcher_icon_background_plum
            LauncherIcon.SEPIA -> R.color.launcher_icon_background_sepia
            LauncherIcon.HIGH_CONTRAST -> R.color.launcher_icon_background_high_contrast
        }
}
